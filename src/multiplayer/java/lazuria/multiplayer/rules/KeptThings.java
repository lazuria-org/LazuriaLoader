package lazuria.multiplayer.rules;

import java.util.ArrayList;
import java.util.List;

/** Things kept over a death go back to their places once (rule {@code players.kept-things}). */
public final class KeptThings {
    private KeptThings() {
    }

    /**
     * Each kept thing goes into its own place where that is free, and is kept no longer. Those whose place something else
     * has, or that have none here, are answered: they are for wherever there is room.
     */
    public static <T> List<T> back(T[] places, T[] kept) {
        List<T> left = new ArrayList<>();
        for (int i = 0; i < kept.length; i++) {
            T thing = kept[i];
            kept[i] = null;
            if (thing != null && i < places.length && places[i] == null) {
                places[i] = thing;
            } else if (thing != null) {
                left.add(thing);
            }
        }
        return left;
    }

    /** Whether nothing is kept. */
    public static boolean none(Object[] kept) {
        for (Object thing : kept) {
            if (thing != null) {
                return false;
            }
        }
        return true;
    }
}
