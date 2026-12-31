package lazuria.multiplayer.game.guest;

import java.net.Socket;
import lazuria.api.Severity;
import lazuria.launch.LoginFeatures;
import lazuria.mods.wideids.WideWire;
import lazuria.multiplayer.game.server.DimensionTravel;
import lazuria.multiplayer.game.server.Host;
import lazuria.multiplayer.game.server.Logins;
import lazuria.multiplayer.game.server.OnlineMode;
import lazuria.multiplayer.game.server.Realms;
import lazuria.multiplayer.game.server.ServerLog;
import lazuria.multiplayer.game.wire.ClientHalves;
import lazuria.multiplayer.game.world.BlockStates;
import lazuria.multiplayer.game.world.ChunkView;
import lazuria.multiplayer.rules.LoginWait;
import lazuria.multiplayer.rules.Placement;
import net.minecraft.network.Connection;
import net.minecraft.network.packet.DisconnectPacket;
import net.minecraft.network.packet.Packet;

/** One connection to the host: before login only a name and an address, after it a player. */
public final class Guest {
    public final Host host;
    public final Connection connection;
    public final String address;
    public final ChunkView view;
    /** Its send queues as the official server's ticks see them: the chunks in flight a move counts. */
    public final lazuria.multiplayer.rules.SendQueues queues = new lazuria.multiplayer.rules.SendQueues();
    public String name = "?";
    public long features;
    public boolean vanilla;
    public GuestPlayer player;
    /** No more packets are handled or sent; the socket closes at {@link #closeAt}. */
    public boolean closed;
    long closeAt = Long.MAX_VALUE;
    public boolean gone;
    /** The guest sent its quit: it leaves once the packets already read this tick ran. */
    public boolean quitting;
    /** A trip sent its respawn already, before the new world took the player ({@link DimensionTravel}). */
    public boolean respawnSent;
    /** It left riding a live vehicle: the official dead rider still watches, but nothing goes down its closed connection. */
    public boolean ghost;
    /** Its player stood in a portal this tick: the official player closes its menu after its chunk. */
    boolean inPortal;
    /** Why it leaves, as the official server logs it. */
    public String leaveReason = "disconnect.quitting";
    /** What it keeps over its death and has not back yet, or null ({@link KeptBag}). */
    net.minecraft.entity.mob.player.PlayerInventory kept;
    /** Who is online, as its client was last told. */
    public String roster = "";
    /** Its own statistics on this host, which mods' code finds while it is their player. */
    public GuestStats stats;
    /** Its player left the world (a kick, a lost connection): once. */
    public boolean loggedOut;
    /** Its wait for a login: the ticks it waited and the name the log knows it by. */
    public final LoginWait login;
    public lazuria.multiplayer.game.server.PlayerLogin authentication;
    /** online-mode: the handshake's key, and the check's answer (a login packet, or the refusal). */
    public String key;
    public volatile Object verdict;
    public boolean checking;
    /** Moves in a row with only air around the player (the official flying kick counts them). */
    int floating;
    public int lastHealth = Integer.MIN_VALUE;
    int digX;
    int digY = -1;
    int digZ;
    long digStart;
    /** The first dig finished too early, broken once its time is up: x, y, z, face, its start tick. */
    int[] lateBreak;
    /** The menu class the guest's client says it has open, from the side channel. */
    public String declaredMenu = "";
    private final lazuria.multiplayer.rules.GuestLines lines = new lazuria.multiplayer.rules.GuestLines();
    /** The slot count of the menu the guest's client declared (its own copy may have fewer than the host's). */
    public int declaredSlots = -1;
    /**
     * Menus whose clicks are refused until the guest acknowledges the refusal (the action id it
     * refused), one entry per menu as the official server keeps it per container: a menu the guest
     * opens afterwards takes clicks.
     */
    public final java.util.Map<net.minecraft.inventory.menu.InventoryMenu, Short> refused = new java.util.WeakHashMap<>();
    public final lazuria.multiplayer.rules.LateRefusal lateRefusal = new lazuria.multiplayer.rules.LateRefusal();
    /**
     * What the guest's current action uses, so a menu it opens can be replayed on the guest's client:
     * {@link Use#BLOCK} x y z, {@link Use#ITEM} slot, {@link Use#ENTITY} id, or {@link Use#NONE}.
     */
    public int[] lastUse = Use.NONE;
    /** The 1.2.5 mod's screen the guest looks at, as the host built it (rule menus.host-screen). */
    public net.minecraft.client.gui.screen.Screen screen;
    /** The block whose use opened it, and its world; null when no block did (rule menus.used-near). */
    public lazuria.multiplayer.game.menus.MenuBlock screenBlock;
    /** The shift, control and alt keys it holds ({@link lazuria.multiplayer.rules.HeldKeys}). */
    public int heldKeys;
    /** How many of its inputs that screen is drawn for in a tick. */
    public final lazuria.multiplayer.rules.TickShare inputs = new lazuria.multiplayer.rules.TickShare();
    /** Which of its messages repeat what that screen did. */
    public final lazuria.multiplayer.rules.ScreenActs screenActs = new lazuria.multiplayer.rules.ScreenActs();
    /** The block of the open menu, when a block opened it: its block entity is synced every tick. */
    public int[] menuBlock;
    /** That block's machine, for a mod's menu (rule menus.block-gone). */
    public lazuria.multiplayer.game.menus.MenuBlock menuMachine;
    /** The last place the host put this guest at, until its client confirms it. */
    final Placement placement = new Placement();
    /** Where the host last had its player: a mod that moves it is told from the guest's own moves by it. */
    final lazuria.multiplayer.rules.KnownPlace stood = new lazuria.multiplayer.rules.KnownPlace();
    /** The host tick at which a packet last went to this guest (the keep-alive's silence). */
    long lastSent;
    /** The guest's own single-player interaction manager, so its mining state is its own. */
    net.minecraft.client.SurvivalInteractionManager manager;

    public Guest(Host host, Socket socket) throws java.io.IOException {
        this.host = host;
        this.address = socket.getInetAddress().getHostAddress();
        this.login = new LoginWait(String.valueOf(socket.getRemoteSocketAddress()));
        socket.setTcpNoDelay(true);
        Connection[] made = new Connection[1];
        try {
            made[0] = new Connection(socket, "Guest connection", new GuestHandler(this));
            this.connection = made[0];
        } finally {
            // its reader reads once the connection is built, mods' constructor code included (rule guests.built-before-read)
            lazuria.multiplayer.HeldSocket.markBuilt(socket, () -> made[0] == null ? 0
                    : ((java.util.List<?>) lazuria.hooks.b173.Access.connection_read_queue(made[0])).size());
        }
        this.view = new ChunkView(this);
    }

    /** A line for the log that this guest's client brought about and may bring about again at once. */
    public void note(String line) {
        String next = lines.next(name, line, host.ticks);
        if (next != null) {
            host.log(next);
        }
    }

    /** A new body can replace the old one before a closing packet arrives. */
    public void forgetMenu() {
        menuBlock = null;
        menuMachine = null;
    }

    public boolean playing() {
        return player != null && !closed && !loggedOut;
    }

    public boolean sync() {
        return LoginFeatures.asked(features, LoginFeatures.HOST_SYNC);
    }

    public boolean wide() {
        return WideWire.enabled() && LoginFeatures.asked(features, LoginFeatures.WIDE_IDS);
    }

    /** The sync of the world this guest's player is in. */
    public Realms.Realm realm() {
        Realms.Realm r = host.realms.of(player.world);
        return r != null ? r : host.realms.home;
    }

    public void send(Packet packet) {
        if (vanilla && packet instanceof lazuria.multiplayer.game.wire.SyncPacket) return;
        if (!closed) {
            lastSent = host.ticks;
            host.stats.sent(packet);
            if (!ghost) {
                connection.send(packet);
                if (packet.getId() != host.settings.packet) {
                    queues.queued(packet.shouldDelay); // the side channel is no packet of the official server
                }
            }
        }
    }

    /** What the entity rides, when there is one. */
    public void ride(net.minecraft.entity.Entity rider) {
        if (rider != null) {
            send(lazuria.multiplayer.game.entities.EntityViews.ride(rider));
        }
    }

    /** A chunk, block or blocks packet: preceded by the full ids above 255 it carries, when negotiated. */
    public void sendBlocks(Packet packet) {
        if (wide()) {
            Object before = WideWire.precede(player.world, packet);
            if (before != null) {
                send((Packet) before);
            }
        }
        send(packet);
        Packet states = BlockStates.of(player.world, packet);
        if (states != null) {
            send(states);
        }
    }

    /** Puts the guest's client at its player's place; its moves count again once it echoes that place. */
    public void place() {
        placement.sent(player.x, player.y, player.z);
        stood.at(player.x, player.y, player.z);
        send(Logins.position(player));
    }

    /**
     * What the official server does on each of the guest's moves after its player's tick: the next
     * waiting chunk's data, then the health when it changed (rules {@code chunks.pacing},
     * {@code health.sync}).
     */
    /** The packet that says nothing: a silent connection ends after a minute, on either side. */
    public static Packet stillHere() {
        return new net.minecraft.network.packet.PingHostPacket();
    }

    /** The end of the host's tick for a playing guest. */
    public void endTick() {
        if (menuBlock != null) lazuria.multiplayer.game.menus.GuestMenus.revokeIfDenied(this);
        if (host.ticks - lastSent > 20) {
            // the official server's keep-alive goes only to a connection that has been quiet
            send(stillHere());
        }
        // what the tick queued goes out now, not after the writer's idle sleep: the chunk queue a
        // guest's next move counts is the official server's in step with its ticks
        connection.interrupt();
    }

    void afterMoveTick() {
        GuestMaps.sendCarriedMaps(player); // the official player's tick, then its maps, then its chunks (rule items.maps)
        view.sendNext(host.settings.chunksPerMove);
        if (inPortal) {
            inPortal = false;
            GuestBody.closeInPortal(player);
        }
        if (player.travelPending) { // the official player's portal trip comes after its chunk
            player.travelPending = false;
            host.as(player, player::travel); // in the player's context; the new world's respawn goes out at once
        }
        if (player.health != lastHealth) {
            lastHealth = player.health;
            net.minecraft.network.packet.PlayerHealthPacket health = new net.minecraft.network.packet.PlayerHealthPacket();
            health.health = lazuria.multiplayer.rules.PlayerHealth.carried(player.health);
            send(health);
        }
    }


    /** The world time {@code time}: every 20 ticks, at a login, a respawn and a dimension change. */
    public void sendTime(long time) {
        net.minecraft.network.packet.WorldTimePacket packet = new net.minecraft.network.packet.WorldTimePacket();
        packet.time = time;
        send(packet);
    }

    /**
     * The guest's network work in the host's tick. A connection still logging in is dropped on the tick after
     * its wait, which reads none of its packets; a packet's error ends this guest's connection alone, as the
     * official server's network loop ends it (rules {@code login.wait} and {@code guests.packet-error}).
     */
    public void tickConnection() {
        try {
            if (player == null && !closed && (authentication == null ? login.expired() : authentication.timedOut())) {
                kick("Took too long to log in");
            } else {
                connection.tick();
            }
            host.logins.quit(this);
            OnlineMode.poll(this);
            if (authentication != null) authentication.tick();
            if (closed && !gone && host.ticks >= closeAt) {
                connection.close("disconnect.closed", new Object[0]);
                connection.tick();
            }
        } catch (RuntimeException | LinkageError | StackOverflowError error) {
            failed(error);
        }
    }

    /** A delayed finish is still this guest's action, even though it now runs outside the network loop. */
    void tickDig() {
        if (lateBreak == null) {
            return;
        }
        try {
            GuestActions.lateBreak(this);
        } catch (RuntimeException | LinkageError | StackOverflowError error) {
            lateBreak = null;
            failed(error);
        }
    }

    private void failed(Throwable error) {
        if (!(error instanceof RuntimeException && ClientHalves.left(host, (RuntimeException) error))
                && !ModActs.left(this, error)) {
            host.settings.diagnostics.log(Severity.ERROR, "guest " + name + ": " + ServerLog.stack(error));
            failPacket(error.toString());
        }
    }

    /**
     * A packet whose handling failed with {@code error} (an exception's text): the official server's network loop
     * logs it and kicks with an internal error, a player after the line, a waiting login before it.
     */
    public void failPacket(String error) {
        String line = "Failed to handle packet: " + error;
        if (player != null) {
            host.log(Severity.WARNING, line);
        }
        kick("Internal server error");
        if (player == null) {
            host.log(Severity.WARNING, line);
        }
    }

    /** Ends the connection with {@code reason}; a connection still logging in is logged as the official server logs it. */
    public void kick(String reason) {
        if (!closed && player == null) {
            host.log(login.disconnecting(reason));
        }
        end(reason);
    }

    /** Ends the connection with {@code reason}, logging nothing (a launch's plan query, a Lazuria answer). */
    public void end(String reason) {
        if (closed) {
            return;
        }
        connection.send(new DisconnectPacket(reason));
        closed = true;
        // the official server logs a kicked player out at once: the others read it left (rule logout.on-kick)
        host.logins.left(this, reason);
        // the writer thread still sends the kick; the socket closes half a second later
        closeAt = host.ticks + 10;
    }
}
