package lazuria.multiplayer.game.wire;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import lazuria.multiplayer.game.guest.Guest;
import lazuria.multiplayer.game.guest.GuestHandler;
import lazuria.multiplayer.game.modcode.SideSplit;
import lazuria.multiplayer.game.server.Host;
import lazuria.multiplayer.modcode.ModBuilds;
import net.minecraft.network.PacketHandler;
import net.minecraft.network.packet.Packet;

/**
 * A Beta mod's own packet from a guest (rule {@code packets.guest-asks}). Such a mod has a build for a client and one for a
 * server, and a host runs the client's: its packet's code does what the mod's server says, and as the host's own player. A
 * guest that sent ModLoaderMP's packet for a new entity ended the host, and RedPower's gave a block any covers. It is left,
 * and named once; {@code host.guest_channels} with the packet's class name lets it through, as that guest's act.
 */
public final class GuestPackets {
    /** By a packet's class: whether a host leaves it, for as long as the game runs. */
    private static final Map<Class<?>, Boolean> LEFT = new ConcurrentHashMap<>();

    private GuestPackets() {
    }

    /** The packet that is let through now: its own code runs. */
    private static Object passing;

    /** Before a mod's packet is handled ({@code ModPackets}): true when that is done with here. */
    public static boolean handled(Object packet, Object handler) {
        if (handler instanceof GuestHandler) {
            Guest guest = ((GuestHandler) handler).guest();
            if (guest.host.accounts != null && guest.player == null) return true;
        }
        if (packet == passing || !(handler instanceof GuestHandler) || packet instanceof SyncPacket || !SideSplit.modClass(packet.getClass())
                || ModBuilds.one(packet.getClass())) {
            return false;
        }
        Guest g = ((GuestHandler) handler).guest();
        String name = packet.getClass().getName();
        if (LEFT.computeIfAbsent(packet.getClass(), type -> leaves(g.host, name)) || g.player == null || g.loggedOut) {
            return true;
        }
        passing = packet;
        try {
            g.host.faults.message("the code of the packet " + name,
                    () -> g.host.as(g.player, () -> ((Packet) packet).handle((PacketHandler) handler)));
        } finally {
            passing = null;
        }
        return true;
    }

    private static boolean leaves(Host host, String name) {
        if (host.settings.guestChannels.contains(name)) {
            return false;
        }
        host.log("the packet " + name + " is left when a guest sends it: the mod's client build takes it for its server's "
                + "(host.guest_channels = [\"" + name + "\"] lets it through)");
        return true;
    }
}
