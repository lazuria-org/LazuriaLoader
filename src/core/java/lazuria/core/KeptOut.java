package lazuria.core;

import java.util.BitSet;
import java.util.Collection;

/**
 * The numbers of blocks and items that are loaded because a mod needs them, and kept out of the game: they are given by
 * no command and shown in no item list. An adapter sets them once its mods are loaded; none is kept out before.
 */
public final class KeptOut {
    private static volatile BitSet numbers = new BitSet();

    private KeptOut() {
    }

    public static void set(Collection<Integer> kept) {
        BitSet out = new BitSet();
        kept.forEach(out::set);
        numbers = out;
    }

    /** Whether nothing is kept out. */
    public static boolean none() {
        return numbers.isEmpty();
    }

    public static boolean contains(int number) {
        return number >= 0 && numbers.get(number);
    }
}
