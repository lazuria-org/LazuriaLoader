package lazuli.loader.adapter.host.game;

import java.net.Socket;
import lazuli.loader.adapter.host.Placement;
import lazuli.loader.adapter.wideids.WideWire;
import lazuli.loader.core.net.LoginFeatures;
import net.minecraft.network.Connection;
import net.minecraft.network.packet.DisconnectPacket;
import net.minecraft.network.packet.Packet;

/** One connection to the host: before login only a name and an address, after it a player. */
final class Guest {
    final Host host;
    final Connection connection;
    final String address;
    final ChunkView view;
    String name = "?";
    long features;
    GuestPlayer player;
    /** No more packets are handled or sent; the socket closes at {@link #closeAt}. */
    boolean closed;
    long closeAt = Long.MAX_VALUE;
    boolean gone;
    /** Ticks the connection waited for its login; the original server kicks at 600. */
    int loginTicks;
    /** online-mode: the handshake's key, and the check's answer (a login packet, or the refusal). */
    String key;
    volatile Object verdict;
    /** Moves in a row with only air around the player (the official flying kick counts them). */
    int floating;
    int lastHealth = Integer.MIN_VALUE;
    /** The world time last sent to this guest (-1 before the first), and the host tick it went out. */
    long sentTime = -1;
    long sentAt;
    int digX;
    int digY = -1;
    int digZ;
    long digStart;
    /** A dig finished too early, broken once its time is up: x, y, z, face. */
    int[] lateBreak;
    /** The menu class the guest's client says it has open, from the side channel. */
    String declaredMenu = "";
    /**
     * Menus whose clicks are refused until the guest acknowledges the refusal (the action id it
     * refused), one entry per menu as the official server keeps it per container: a menu the guest
     * opens afterwards takes clicks.
     */
    final java.util.Map<net.minecraft.inventory.menu.InventoryMenu, Short> refused = new java.util.WeakHashMap<>();
    /**
     * What the guest's current action uses, so a menu it opens can be replayed on the guest's client:
     * {@link Use#BLOCK} x y z, {@link Use#ITEM} slot, {@link Use#ENTITY} id, or {@link Use#NONE}.
     */
    int[] lastUse = Use.NONE;
    /** The block of the open menu, when a block opened it: its block entity is synced every tick. */
    int[] menuBlock;
    /** The last place the host put this guest at, until its client confirms it. */
    final Placement placement = new Placement();
    /** Login or respawn: the place is sent once the chunk the guest stands in has gone out. */
    boolean placeWhenFilled;
    /** The guest's own single-player interaction manager, so its mining state is its own. */
    net.minecraft.client.SurvivalInteractionManager manager;

    Guest(Host host, Socket socket) throws java.io.IOException {
        this.host = host;
        this.address = socket.getInetAddress().getHostAddress();
        socket.setTcpNoDelay(true);
        this.connection = new Connection(socket, "Guest connection", new GuestHandler(this));
        this.view = new ChunkView(this);
    }

    boolean playing() {
        return player != null && !closed;
    }

    boolean wide() {
        return WideWire.enabled() && LoginFeatures.asked(features, LoginFeatures.WIDE_IDS);
    }

    /** The sync of the world this guest's player is in. */
    Realms.Realm realm() {
        Realms.Realm r = host.realms.of(player.world);
        return r != null ? r : host.realms.home;
    }

    void send(Packet packet) {
        if (!closed) {
            host.stats.sent(packet);
            connection.send(packet);
        }
    }

    /** A chunk, block or blocks packet: preceded by the full ids above 255 it carries, when negotiated. */
    void sendBlocks(Packet packet) {
        if (wide()) {
            Object before = WideWire.precede(player.world, packet);
            if (before != null) {
                send((Packet) before);
            }
        }
        send(packet);
    }

    /** Puts the guest's client at its player's place; its moves count again once it echoes that place. */
    void place() {
        placement.sent(player.x, EntityViews.feet(player), player.z);
        send(Logins.position(player));
    }

    /** Login or respawn: no move counts until the place is sent, once the guest's own chunk is out. */
    void placeWhenFilled() {
        placement.hold();
        placeWhenFilled = true;
    }

    /** Each tick: sends a held place once the chunk under the guest has gone out. */
    void placeIfFilled() {
        if (placeWhenFilled && view.filled(net.minecraft.util.math.MathHelper.floor(player.x),
                net.minecraft.util.math.MathHelper.floor(player.z))) {
            placeWhenFilled = false;
            place();
        }
    }

    /** Each tick: the world time when {@link lazuli.loader.adapter.host.TimeSync} says it is due. */
    void sendTime(long ticks) {
        long now = player.world.getTime();
        if (lazuli.loader.adapter.host.TimeSync.due(ticks, now, sentTime, sentAt)) {
            sendTimeNow(ticks, now);
        }
    }

    /** The world time {@code time} now (a login, a dimension change), remembered for the jump check. */
    void sendTimeNow(long ticks, long time) {
        net.minecraft.network.packet.WorldTimePacket packet = new net.minecraft.network.packet.WorldTimePacket();
        packet.time = time;
        send(packet);
        sentTime = time;
        sentAt = ticks;
    }

    void kick(String reason) {
        if (closed) {
            return;
        }
        connection.send(new DisconnectPacket(reason));
        closed = true;
        // the writer thread still sends the kick; the socket closes half a second later
        closeAt = host.ticks + 10;
    }
}
