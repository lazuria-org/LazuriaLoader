package lazuria.core;

import java.util.function.BiPredicate;

/** Two crafting grids of one size, row by row, an empty cell null. Beta takes a shaped recipe laid out either way round. */
public final class MirroredGrids {
    private MirroredGrids() {
    }

    /**
     * Whether what is laid out as {@code b} is drawn also makes {@code a}, but only as its mirror image: each grid can
     * then be told from the other by the way it is laid.
     */
    public static <T> boolean hides(T[] a, T[] b, int width, BiPredicate<T, T> same) {
        return a.length == b.length && fits(a, b, width, true, same) && !fits(a, b, width, false, same);
    }

    private static <T> boolean fits(T[] a, T[] b, int width, boolean mirrored, BiPredicate<T, T> same) {
        for (int i = 0; i < b.length; i++) {
            T other = a[mirrored ? i - i % width + width - 1 - i % width : i];
            if (other == null || b[i] == null ? other != b[i] : !same.test(other, b[i])) {
                return false;
            }
        }
        return true;
    }
}
