package lazuria.multiplayer.rules;

/**
 * How near a player is to a block it uses, as the official server's use of a block asks it (rule {@code menus.used-near}):
 * within 8 blocks of its feet from the block's middle.
 */
public final class UseRange {
    private static final double REACH = 64.0;
    /** No window is wider or higher than so many of the game's points. */
    private static final int WIDEST = 16384;

    private UseRange() {
    }

    /** Whether a player whose feet are there uses the block at {@code block} x, y, z. */
    public static boolean usable(double x, double feet, double z, int... block) {
        double dx = x - (block[0] + 0.5);
        double dy = feet - (block[1] + 0.5);
        double dz = z - (block[2] + 0.5);
        return dx * dx + dy * dy + dz * dz < REACH;
    }

    /** Whether a screen of that size is one a client can show: a screen lays out what it holds by it. */
    public static boolean screen(int width, int height) {
        return width > 0 && height > 0 && width <= WIDEST && height <= WIDEST;
    }
}
