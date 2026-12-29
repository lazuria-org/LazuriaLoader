package lazuria.multiplayer.rules;

import java.util.function.IntPredicate;

/**
 * The shift, control and alt keys a guest holds, as its host hears of them (rule {@code guest.held-keys}), a bit each.
 * No other key changes what a click does in the mods this host runs, so a guest's other keys are told of nowhere.
 */
public final class HeldKeys {
    /** LWJGL's numbers: the left and right shift, control and alt. */
    private static final int[] KEYS = {42, 54, 29, 157, 56, 184};

    private HeldKeys() {
    }

    /** The wire carries a click, never the state of the host's mouse during that click. */
    public static boolean localMouse(boolean guestPass, boolean acting) {
        return !guestPass && !acting;
    }

    public static int of(IntPredicate down) {
        int held = 0;
        for (int i = 0; i < KEYS.length; i++) {
            held |= down.test(KEYS[i]) ? 1 << i : 0;
        }
        return held;
    }

    public static boolean down(int held, int key) {
        for (int i = 0; i < KEYS.length; i++) {
            if (KEYS[i] == key) {
                return (held >> i & 1) != 0;
            }
        }
        return false;
    }
}
