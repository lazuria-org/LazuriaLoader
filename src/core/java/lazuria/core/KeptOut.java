package lazuria.core;

import java.util.BitSet;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import java.util.function.IntFunction;
import java.util.function.ToIntFunction;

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

    /**
     * The numbers that are still of what was made on them. A mod whose settings name one puts its own block or item on
     * it (Railcraft's loaders on 4094, where 1.2.5's nether brick had gone), and that is not kept out.
     */
    public static Set<Integer> standing(Collection<?> made, ToIntFunction<Object> number, IntFunction<Object> holder) {
        Set<Integer> numbers = new HashSet<>();
        for (Object one : made) {
            int at = number.applyAsInt(one);
            if (holder.apply(at) == one) {
                numbers.add(at);
            }
        }
        return numbers;
    }

    public static boolean contains(int number) {
        return number >= 0 && numbers.get(number);
    }
}
