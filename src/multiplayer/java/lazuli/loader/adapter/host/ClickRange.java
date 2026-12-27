package lazuli.loader.adapter.host;

/**
 * A menu click at a slot index the menu does not have. The original server's menu code reads its slot list at
 * the index for button 0 and 1 (a click outside the window, -999, aside) before it changes anything, so such a
 * click fails there with the list's index error, and its network loop ends the connection.
 */
public final class ClickRange {
    /** The index of a click outside the window: it drops the cursor's stack. */
    public static final int OUTSIDE_WINDOW = -999;

    private ClickRange() {
    }

    /** Whether a click at {@code slot} with {@code button} reads past a menu of {@code slots} slots. */
    public static boolean outside(int slot, int button, int slots) {
        return (button == 0 || button == 1) && slot != OUTSIDE_WINDOW && (slot < 0 || slot >= slots);
    }

    /** The error such a click fails with, as the log names it. */
    public static String error(int slot, int slots) {
        return "java.lang.IndexOutOfBoundsException: Index " + slot + " out of bounds for length " + slots;
    }
}
