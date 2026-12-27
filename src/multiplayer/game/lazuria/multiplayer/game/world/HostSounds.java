package lazuria.multiplayer.game.world;

import lazuria.multiplayer.game.guest.Guest;
import lazuria.multiplayer.game.server.Host;
import lazuria.multiplayer.game.wire.SyncPacket;
import net.minecraft.network.packet.Packet;
import net.minecraft.world.World;

/** A host world's positional sounds, passed on to the guests who hear them. */
public final class HostSounds {
    private HostSounds() {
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
