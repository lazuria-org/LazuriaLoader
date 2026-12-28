package lazuria.multiplayer.game.joined;

import net.minecraft.entity.mob.player.PlayerEntity;

/**
 * Guest: a mod's code that moves this client's player far in its own tick (rule {@code guest.own-jumps}). TF2's teleporter
 * runs here as in single player and sent the player to the other pad itself; the host, which had not yet, put it out for
 * moving too quickly. Such a jump is taken back before the host hears of it: the same code runs there and moves the player.
 */
public final class OwnJumps {
    /** A move of over 10 blocks is no player's own, and ends a guest's connection. */
    private static final double FAR = 100.0;
    private static PlayerEntity ticking;
    private static double x;
    private static double y;
    private static double z;

    private OwnJumps() {
    }

    public static void begins(PlayerEntity player) {
        ticking = GuestSync.joined() ? player : null;
        x = player.x;
        y = player.y;
        z = player.z;
    }

    /** Its tick is over but for telling the host where it is. */
    public static void ends(PlayerEntity player) {
        if (ticking == player && player.vehicle == null && player.squaredDistanceTo(x, y, z) > FAR) {
            player.setPosition(x, y, z);
        }
        ticking = null;
    }
}
