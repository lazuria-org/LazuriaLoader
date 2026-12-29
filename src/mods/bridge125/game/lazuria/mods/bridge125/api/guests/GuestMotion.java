package lazuria.mods.bridge125.api.guests;

import java.lang.ref.WeakReference;
import lazuria.core.WeakIdentities;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.world.World;

/**
 * How a guest moves, for a 1.2.5 item that reads it on the host ({@code mods/patches/WornMotion}). A guest's client moves
 * it and tells where it is; the host's own player of it only stands or falls there, so an item that waits for its wearer
 * to rise (the leap of IC2's quantum boots) never saw it, and the leap was free.
 */
public final class GuestMotion {
    // A respawn keeps both the name and the network id. Neither identifies a continuous climb.
    private static final WeakIdentities<PlayerEntity, Move> MOVES = new WeakIdentities<>();

    private static final class Move {
        WeakReference<World> world;
        long time;
        double height;
        double rise;
        double x;
        double y;
        double z;
    }

    private GuestMotion() {
    }

    /** Before the item ticks: the guest's upward motion is what its client did since the last tick; standing is not rising. */
    public static void lend(PlayerEntity player) {
        if (!GuestKeys.isGuest(player)) {
            return;
        }
        Move move = MOVES.getOrCreate(player, Move::new);
        long time = player.world.getTime();
        if (move.world == null || move.world.get() != player.world) {
            move.world = new WeakReference<>(player.world);
            move.time = time;
            move.height = player.y;
            move.rise = 0;
        } else if (move.time != time) {
            move.time = time;
            move.rise = player.y - move.height;
            move.height = player.y;
        }
        move.x = player.velocityX;
        move.y = player.velocityY;
        move.z = player.velocityZ;
        player.velocityY = move.rise > 0 ? move.rise : Math.min(player.velocityY, -0.01);
    }

    /** After it: the push it gave is the client's own, which gave it there. */
    public static void takeBack(PlayerEntity player) {
        Move move = GuestKeys.isGuest(player) ? MOVES.get(player) : null;
        if (move != null && move.world.get() == player.world) {
            player.velocityX = move.x;
            player.velocityY = move.y;
            player.velocityZ = move.z;
        }
    }

    static void left(PlayerEntity player) {
        MOVES.remove(player);
    }
}
