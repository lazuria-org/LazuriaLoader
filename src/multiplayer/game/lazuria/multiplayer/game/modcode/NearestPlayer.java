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
        return block(player, reader, null, 0, 0, 0);
    }

    /** The statistics a mod's object asks: those of the guest it means ({@link #of}, rule {@code guest.own-statistics}). */
    public static Object stats(Object stats, Object reader) {
        Object means = of(null, reader);
        Object own = means instanceof lazuria.multiplayer.game.guest.GuestPlayer
                ? ((lazuria.multiplayer.game.guest.GuestPlayer) means).guest.stats : null;
        return own == null ? stats : own;
    }

    public static Object block(Object player, Object reader, Object world, int x, int y, int z) {
        Host host = Host.running;
        // A mod's worker can run this same bytecode while the host changes dimensions or guests.
        if (host == null || Thread.currentThread() != host.gameThread || host.context != null && !host.borrowed) {
            return player;
        }
        if (reader instanceof BlockEntity) {
            BlockEntity at = (BlockEntity) reader;
            return near(host, player, at.world, at.x + 0.5, at.y + 0.5, at.z + 0.5);
        }
        if (reader instanceof Entity && !(reader instanceof ClientPlayerEntity)) {
            Entity at = (Entity) reader;
            return near(host, player, at.world, at.x, at.y, at.z);
        }
        return reader instanceof Block && world instanceof World
                ? near(host, player, (World) world, x + 0.5, y + 0.5, z + 0.5) : player;
    }

    private static Object near(Host host, Object player, World world, double x, double y, double z) {
        if (world == null || host.realms.of(world) == null) {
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
