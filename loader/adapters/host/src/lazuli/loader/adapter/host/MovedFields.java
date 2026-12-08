package lazuli.loader.adapter.host;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.Predicate;

/**
 * The field mirror's book of what a guest may have missed. A change goes only to a guest that has its
 * chunk's data ({@link #reaches}): sent between the chunk's announcement and its data, it would land on
 * no block entity and, since only changes are sent, never come again. So each block entity keeps the
 * fields the host has changed since the mirror first saw it ({@link #changed}), and those follow every
 * send of its chunk's data ({@link #since}) at their values then.
 */
public final class MovedFields<B> {
    private final Map<B, Long> moved = new IdentityHashMap<>();

    /** Whether a change reaches a guest: only once its chunk's data went out. */
    public static boolean reaches(boolean chunkDataSent) {
        return chunkDataSent;
    }

    /** Fields of {@code be} changed on the host; bit {@code i} is field {@code i}. */
    public void changed(B be, long mask) {
        if (mask != 0) {
            moved.merge(be, mask, (a, b) -> a | b);
        }
    }

    /** The fields to send right after {@code be}'s chunk data: every field the host changed so far. */
    public long since(B be) {
        Long mask = moved.get(be);
        return mask == null ? 0 : mask;
    }

    /** Drops the block entities that left the world. */
    public void forget(Predicate<B> gone) {
        moved.keySet().removeIf(gone);
    }
}
