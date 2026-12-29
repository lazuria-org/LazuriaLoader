package lazuria.multiplayer.game.modcode;

import lazuria.multiplayer.game.server.Host;
import net.minecraft.block.Block;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.entity.mob.player.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.world.World;

/** The host's answer to a mod entity's read of the game's player (rule {@code mods.local-player}). */
public final class NearestPlayer {
    private NearestPlayer() {
    }

    public static Object of(Object player, Object reader) {
        if (reader instanceof BlockEntity) {
            BlockEntity at = (BlockEntity) reader;
            return near(player, at.world, at.x + 0.5, at.y + 0.5, at.z + 0.5);
        }
        if (reader instanceof Entity && !(reader instanceof ClientPlayerEntity)) {
            Entity at = (Entity) reader;
            return near(player, at.world, at.x, at.y, at.z);
        }
        return player;
    }

    public static Object block(Object player, Object reader, Object world, int x, int y, int z) {
        return reader instanceof Block && world instanceof World
                ? near(player, (World) world, x + 0.5, y + 0.5, z + 0.5) : of(player, reader);
    }

    private static Object near(Object player, World world, double x, double y, double z) {
        Host host = Host.running;
        if (host == null || (host.context != null && !host.borrowed) || world == null || host.realms.of(world) == null) {
            return player;
        }
        Object best = player;
        double far = Double.MAX_VALUE;
        for (Object o : world.players) {
            if (o instanceof ClientPlayerEntity && o != host.hidden) {
                Entity p = (Entity) o;
                double d = (p.x - x) * (p.x - x) + (p.y - y) * (p.y - y) + (p.z - z) * (p.z - z);
                if (d < far) {
                    far = d;
                    best = o;
                }
            }
        }
        return best;
    }
}
