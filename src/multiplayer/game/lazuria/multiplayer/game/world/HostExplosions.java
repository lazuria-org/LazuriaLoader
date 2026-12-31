package lazuria.multiplayer.game.world;

import java.util.LinkedHashSet;
import lazuria.multiplayer.game.guest.Guest;
import lazuria.multiplayer.game.server.Host;
import net.minecraft.network.packet.ExplosionPacket;
import net.minecraft.world.World;
import net.minecraft.world.explosion.Explosion;

/**
 * An explosion in a host's world (rule {@code world.explosion}). Its blocks break as on the official
 * server: a dedicated host shows no particles, whose positions would draw from the world's generator
 * (a LAN host's own player still sees them). Each guest within 64 blocks of it in that world gets the
 * explosion packet when it goes off, and its client plays the sound and particles; no host sound goes
 * out for it.
 */
public final class HostExplosions {
    /** True while an explosion breaks its blocks: its sound is the guests' own. */
    public static boolean running;

    private HostExplosions() {
    }

    public static void blocks(Host host, World world, Explosion explosion) {
        running = true;
        try {
            if (host.plugins.active()) {
                host.edits.explosion(world, explosion, () -> explosion.damageBlocks(!host.settings.dedicated()));
            } else {
                explosion.damageBlocks(!host.settings.dedicated());
            }
        } finally {
            running = false;
        }
        for (Guest g : host.playingIn(world)) {
            double dx = explosion.x - g.player.x, dy = explosion.y - g.player.y, dz = explosion.z - g.player.z;
            if (dx * dx + dy * dy + dz * dz < 64.0 * 64.0) {
                ExplosionPacket packet = new ExplosionPacket();
                packet.x = explosion.x;
                packet.y = explosion.y;
                packet.z = explosion.z;
                packet.power = explosion.power;
                // the official packet keeps the explosion's own set, so its cells go out in that set's order (rule world.explosion)
                packet.damagedBlocks = new LinkedHashSet<Object>(explosion.damagedBlocks);
                g.send(packet);
            }
        }
    }
}
