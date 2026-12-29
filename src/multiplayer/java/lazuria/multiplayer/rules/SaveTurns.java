package lazuria.multiplayer.rules;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Whose turn it is in a world's save (rule {@code saves.turns}). The game's save walks its list of chunks from the front
 * and ends after 24 changed ones, so with more than that changing all the time those at the end were never written. A
 * chunk that was written goes to the end of the list: each save starts with those that wait longest. Some go before all
 * others, in the order given.
 */
public final class SaveTurns<T> {
    private final Set<T> written = new LinkedHashSet<>();

    /** A save begins: those go to the front of the list, the others stay in their order. */
    public void before(List<T> chunks, Collection<T> first) {
        if (first.isEmpty()) {
            return;
        }
        arrange(chunks, present(chunks, first), true);
    }

    /** One is written, by a save or as it is let go. */
    public void written(T chunk) {
        written.add(chunk);
    }

    /** The save is over: what it wrote goes to the end of the list. Answers what was written since the last time. */
    public Set<T> after(List<T> chunks) {
        Set<T> done = new LinkedHashSet<>(written);
        written.clear();
        if (!done.isEmpty()) {
            arrange(chunks, present(chunks, done), false);
        }
        return done;
    }

    /** A chunk let go since must not return. The set of candidates is usually one, the world thousands. */
    public static <T> Set<T> present(List<T> chunks, Collection<T> candidates) {
        Set<T> kept = new LinkedHashSet<>(candidates);
        if (kept.size() <= 1) {
            kept.retainAll(chunks);
        } else {
            Set<T> missing = new java.util.HashSet<>(kept);
            for (T chunk : chunks) {
                missing.remove(chunk);
                if (missing.isEmpty()) {
                    break;
                }
            }
            kept.removeAll(missing);
        }
        return kept;
    }

    private static <T> void arrange(List<T> chunks, Set<T> moved, boolean front) {
        if (moved.isEmpty()) {
            return;
        }
        if (moved.size() == 1) {
            T chunk = moved.iterator().next();
            chunks.remove(chunk);
            chunks.add(front ? 0 : chunks.size(), chunk);
            return;
        }
        List<T> order = new ArrayList<>(chunks.size());
        if (front) {
            order.addAll(moved);
        }
        for (T chunk : chunks) {
            if (!moved.contains(chunk)) {
                order.add(chunk);
            }
        }
        if (!front) {
            order.addAll(moved);
        }
        chunks.clear();
        chunks.addAll(order);
    }
}
