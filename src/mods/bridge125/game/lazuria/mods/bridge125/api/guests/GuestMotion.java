package lazuria.mods.bridge125.api.guests;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.entity.mob.player.PlayerEntity;

/**
 * How a guest moves, for a 1.2.5 item that reads it on the host ({@code mods/patches/WornMotion}). A guest's client moves
 * it and tells where it is; the host's own player of it only stands or falls there, so an item that waits for its wearer
 * to rise (the leap of IC2's quantum boots) never saw it, and the leap was free.
 */
public final class GuestMotion {
    /** By the guest's name: the world time and height of its last tick, how far it rose since, and its own motion. */
    private static final Map<String, double[]> MOVES = new HashMap<>();

    private GuestMotion() {
    }

    /** Before the item ticks: the guest's upward motion is what its client did since the last tick; standing is not rising. */
    public static void lend(PlayerEntity player) {
        if (!GuestKeys.isGuest(player)) {
            return;
        }
        double[] move = MOVES.computeIfAbsent(player.name, name -> new double[] {-1, player.y, 0, 0, 0, 0});
        long time = player.world.getTime();
        if (move[0] != time) {
            move[0] = time;
            move[2] = player.y - move[1];
            move[1] = player.y;
        }
        move[3] = player.velocityX;
        move[4] = player.velocityY;
        move[5] = player.velocityZ;
        player.velocityY = move[2] > 0 ? move[2] : Math.min(player.velocityY, -0.01);
    }

    /** After it: the push it gave is the client's own, which gave it there. */
    public static void takeBack(PlayerEntity player) {
        double[] move = GuestKeys.isGuest(player) ? MOVES.get(player.name) : null;
        if (move != null) {
            player.velocityX = move[3];
            player.velocityY = move[4];
            player.velocityZ = move[5];
        }
    }

    static void left(PlayerEntity player) {
        MOVES.remove(player.name);
    }
}
