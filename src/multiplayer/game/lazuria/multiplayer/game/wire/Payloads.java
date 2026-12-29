package lazuria.multiplayer.game.wire;

import java.io.DataInputStream;
import java.io.IOException;
import lazuria.core.Hooks;
import lazuria.launch.LoginFeatures;
import lazuria.multiplayer.HostWire;
import lazuria.multiplayer.rules.PlainText;
import lazuria.multiplayer.game.guest.Guest;
import lazuria.multiplayer.game.joined.GuestSync;
import lazuria.multiplayer.game.server.Host;
import lazuria.multiplayer.rules.WatchedPackets;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.network.Connection;
import net.minecraft.network.packet.Packet;

/**
 * Mods' custom payloads on the host side channel (host-contract.md, "Custom payloads"). Beta has no
 * packet 250, so a payload rides in the side channel's payload message, both ways. It exists between a guest and
 * a host whose plans name the same 1.2.5 mod set ({@code ids.same-plan}), and with other mods where the guest
 * asked for it at login and the host opened it: an older loader does neither, and plays without. Without mods
 * nothing here fires and no payload is written, and one that arrives anyway ends the connection. What is done with
 * a payload is the 1.2.5 bridge's and the mods' patches': this class only carries it and tells them through the
 * hook sites below.
 */
public final class Payloads {
    /** A payload arrived: the connection, the guest's player on the host (null on a guest), channel, data. */
    static final String RECEIVED = "hosting.payload";
    /** A block entity whose save data went to guests; a listener's result is its {channel, data}, or null. */
    static final String DESCRIPTION = "hosting.description";
    /** A connection joined: the connection and the guest's player on the host (null on a guest). */
    static final String CONNECTED = "hosting.connected";
    /** A connection left: the connection, the guest's player on the host (null on a guest), the reason. */
    static final String DISCONNECTED = "hosting.disconnected";
    private static final boolean MODS_125 = System.getProperty(lazuria.launch.Resolve.AGREEMENT, "")
            .contains(lazuria.launch.Resolve.MODS_125);
    private static final boolean MODS = Boolean.getBoolean(lazuria.launch.Resolve.MODS);
    /** The payload, without data, by which a host opens the channel to a guest that asked for it. */
    private static final String OPEN = "Lazuria|Open";
    private static Connection joined;
    /** On a guest: whether its host opened the channel. */
    private static boolean opened;
    private static final java.util.Set<String> FIRST = java.util.Collections.synchronizedSet(new java.util.HashSet<>());

    /** So many are named: a guest makes up as many channels as it likes. */
    private static final int CHANNELS = 200;

    private Payloads() {
    }

    /** Whether the plan carries 1.2.5 mods. */
    public static boolean mods125() {
        return MODS_125;
    }

    /** All this client asks for at login. */
    public static int login() {
        return LoginFeatures.HOST_SYNC | LoginFeatures.PLAYER_LIST | asks();
    }

    /** What this client asks for at login: the channel, when it has mods. */
    public static int asks() {
        return MODS || MODS_125 ? LoginFeatures.MOD_MESSAGES : 0;
    }

    /** On the host: whether that guest takes payloads. */
    private static boolean open(Guest g) {
        return MODS_125 || MODS && LoginFeatures.asked(g.features, LoginFeatures.MOD_MESSAGES);
    }

    /**
     * A guest's payload, on the host, run as that guest's action (the client's player is the guest's, as for
     * its clicks); a handler that throws fails only that payload ({@code ModFaults}).
     */
    public static void fromGuest(Guest g, DataInputStream in) throws IOException {
        HostWire.Payload payload = read(in, open(g));
        if (lazuria.multiplayer.game.menus.HostScreens.drops(g) || g.player == null || g.loggedOut) {
            return;
        }
        first("from guests", payload.channel, g.host::log);
        g.host.faults.message("the payload handlers of channel " + PlainText.logged(payload.channel), () -> g.host.as(g.player,
                () -> lazuria.multiplayer.game.menus.GuestMenus.message(g.player,
                        () -> Hooks.fire(RECEIVED, g.connection, g.player, payload.channel, payload.data))));
    }

    /** The host's payload, on a guest. */
    public static void fromHost(DataInputStream in) throws IOException {
        HostWire.Payload payload = read(in, asks() != 0);
        if (OPEN.equals(payload.channel)) {
            opened = true;
            return;
        }
        first("from the host", payload.channel, Payloads::guestLog);
        if (joined != null) {
            Hooks.fire(RECEIVED, joined, null, payload.channel, payload.data);
        }
    }

    private static HostWire.Payload read(DataInputStream in, boolean open) throws IOException {
        if (!open) {
            throw new IOException("a custom payload on a connection that did not ask for them");
        }
        return new HostWire.Payload(in);
    }

    /** A mod's payload from a guest's client to its host; false when no host that takes it has this client. */
    public static boolean send(String channel, byte[] data) {
        if (!MODS_125 && !opened || joined == null || !GuestSync.joined()) {
            return false;
        }
        first("to the host", channel, Payloads::guestLog);
        lazuria.multiplayer.game.menus.HostScreens.mark();
        GuestSync.minecraft.getNetworkHandler().sendPacket(packet(channel, data, false));
        return true;
    }

    /**
     * The 1.2.5 description of a block entity whose save data a guest gets (Forge's
     * {@code getDescriptionPacket}), in the same delayed queue right behind it; null without one. Mod code
     * the host calls where single player would not, so it runs through the host's {@link
     * lazuria.multiplayer.modcode.ModFaults}: one that throws leaves that description out.
     */
    public static Description description(Host host, BlockEntity be, Description last) {
        if (!MODS_125) {
            return null;
        }
        Object found = host.descriptions.call(be, () -> "the description of " + be.getClass().getName()
                + " at " + be.x + " " + be.y + " " + be.z, host.ticks, () -> Hooks.fire(DESCRIPTION, be).result());
        if (!(found instanceof Object[])) {
            return null;
        }
        Object[] described = (Object[]) found;
        first("to guests", (String) described[0], host::log);
        return Description.of(last, (String) described[0], (byte[]) described[1]);
    }

    /**
     * A mod's payload from this host to each guest that sees the block, at once: what a mod's machine there does
     * is told before a change that takes it away. Of a guest's player in place of the world, to that guest alone. False
     * on a client that hosts nobody.
     */
    public static boolean toSeers(Object world, int x, int z, String channel, byte[] data) {
        Host host = Host.running;
        if (host == null) {
            return false;
        }
        if (world instanceof lazuria.multiplayer.game.guest.GuestPlayer) {
            Guest g = ((lazuria.multiplayer.game.guest.GuestPlayer) world).guest;
            if (open(g)) {
                g.send(packet(channel, data, false));
            }
            return open(g);
        }
        WatchedPackets.send(host.playingIn((net.minecraft.world.World) world), g -> open(g) && g.view.hasBlock(x, z), true, () -> {
            first("to guests", channel, host::log);
            return packet(channel, data, false);
        }, Guest::send);
        return true;
    }

    /** Keep the bytes before compression. A mod may reuse the buffer for its next update. */
    public static final class Description {
        private final String channel;
        private final byte[] data;

        private Description(String channel, byte[] data) {
            this.channel = channel;
            this.data = data.clone();
        }

        public static Description of(Description last, String channel, byte[] data) {
            if (last != null && last.channel.equals(channel) && java.util.Arrays.equals(last.data, data)) {
                return last;
            }
            return new Description(channel, data);
        }

        public Packet packet() {
            return Payloads.packet(channel, data, true);
        }
    }

    private static Packet packet(String channel, byte[] data, boolean delayed) {
        SyncPacket packet = SyncPacket.payload(channel, data);
        packet.shouldDelay = delayed;
        return packet;
    }

    /** Logs the first payload of each way and channel: a run shows which channels carried data. */
    private static void first(String way, String channel, java.util.function.Consumer<String> log) {
        if (FIRST.size() < CHANNELS && FIRST.add(way + " " + channel)) {
            log.accept("custom payloads " + way + " on channel " + PlainText.logged(channel));
        }
    }

    /** A guest logged in, on the host. */
    public static void joined(Guest g) {
        if (!MODS_125 && open(g)) {
            g.send(packet(OPEN, new byte[0], false));
        }
        if (MODS_125) {
            Hooks.fire(CONNECTED, g.connection, g.player);
        }
    }

    /** A guest left, on the host. */
    public static void left(Guest g, String reason) {
        if (MODS_125) {
            Hooks.fire(DISCONNECTED, g.connection, g.player, reason);
        }
    }

    /** This client joined a host with the same tables and plan. */
    public static void joined(net.minecraft.client.network.handler.ClientNetworkHandler handler) {
        opened = false;
        joined = asks() == 0 ? null : connection(handler);
        if (MODS_125) {
            Hooks.fire(CONNECTED, joined, null);
        }
    }

    private static void guestLog(String line) {
        GuestSync.settings.diagnostics.log(lazuria.api.Severity.INFO, line);
    }

    /** Each tick of a joined client: once it left its host's world, the bridge hears of it. */
    public static void stillJoined(boolean still) {
        if (!still && joined != null) {
            try {
                if (MODS_125) {
                    Hooks.fire(DISCONNECTED, joined, null, "disconnect.quitting");
                }
            } finally {
                joined = null;
            }
        }
    }

    /** The client's connection, which its network handler keeps private. */
    private static Connection connection(Object handler) {
        for (java.lang.reflect.Field field : handler.getClass().getDeclaredFields()) {
            if (field.getType() == Connection.class) {
                try {
                    field.setAccessible(true);
                    return (Connection) field.get(handler);
                } catch (IllegalAccessException error) {
                    throw new IllegalStateException(error);
                }
            }
        }
        throw new IllegalStateException("no connection in " + handler.getClass().getName());
    }
}
