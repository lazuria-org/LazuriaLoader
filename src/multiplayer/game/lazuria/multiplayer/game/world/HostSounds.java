package lazuria.multiplayer.game.world;

import lazuria.multiplayer.game.guest.Guest;
import lazuria.multiplayer.game.joined.GuestWorld;
import lazuria.multiplayer.game.server.Host;
import lazuria.multiplayer.game.wire.SyncPacket;
import net.minecraft.network.packet.Packet;
import net.minecraft.world.World;

/** A host world's positional sounds, passed on to the guests who hear them. */
public final class HostSounds {
    /** Within the random display ticks around the host's own player: each client has its own. */
    public static boolean displaying;

    private HostSounds() {
    }

    /** A sound of the game's world while no guest's action, explosion or prediction runs, whose sounds go another way. */
    public static void played(World world, String name, double x, double y, double z, float volume, float pitch) {
        Host host = Host.running;
        if (!displaying && name != null && host != null && host.realms.of(world) != null && host.context == null
                && !HostExplosions.running && !GuestWorld.predicting()) {
            sound(host, host.realms.of(world).world, name, x, y, z, volume, pitch);
        }
    }

    /**
     * A positional sound of the host's world (a block entity's loop, a block, an explosion): to each
     * guest in this world within the distance the game's sound engine hears it at (16 blocks, more
     * when louder). The original server sends no sounds, since its client plays them from its own
     * copy of the code; a single-player mod plays them only where the world is not multiplayer.
     */
    public static void sound(Host host, World world, String name, double x, double y, double z, float volume, float pitch) {
        double range = volume > 1.0f ? 16.0 * volume : 16.0;
        Packet packet = null;
        for (Guest g : host.playingIn(world)) {
            double dx = g.player.x - x;
            double dy = g.player.y - y;
            double dz = g.player.z - z;
            if (dx * dx + dy * dy + dz * dz < range * range) {
                packet = packet != null ? packet : SyncPacket.sound(name, x, y, z, volume, pitch);
                g.send(packet);
            }
        }
    }
}
