package lazuria.multiplayer.rules;

import java.util.function.Predicate;
import lazuria.core.WeakIdentities;

/**
 * The field mirror's book of what a guest may have missed. A change goes only to a guest that has its
 * chunk's data ({@link #reaches}): sent between the chunk's announcement and its data, it would land on
 * no block entity and, since only changes are sent, never come again. So each block entity keeps the
 * fields the host has changed since the mirror first saw it ({@link #changed}), and those follow every
 * send of its chunk's data ({@link #since}) at their values then.
 */
public final class MovedFields<B> {
    private final WeakIdentities<B, Long> moved = new WeakIdentities<>();

    /** Whether a change reaches a guest: only once its chunk's data went out. */
    public static boolean reaches(boolean chunkDataSent) {
        return chunkDataSent;
    }

    /**
     * The numbers among fields of these types: what a screen's gauges read. A guest is told them once as it opens a block
     * entity's screen, changed or not. Flags and texts stay out: a block entity sets some up for itself on each side. So does a
     * nothing that never was more on the host ({@code changed}, the fields that were another value there): IC2 keeps the charge
     * that its own message tells the screen in a field the host never sets, and our nothing, which comes behind that message,
     * emptied the bar of a full machine.
     */
    public static long numbers(Class<?>[] types, long[] bits, long changed) {
        long mask = 0;
        for (int i = 0; i < types.length; i++) {
            boolean number = types[i].isPrimitive() && types[i] != boolean.class;
            mask |= number && (bits[i] != 0 || (changed >>> i & 1) != 0) ? 1L << i : 0;
        }
        return mask;
    }

    /** Fields of {@code be} changed on the host; bit {@code i} is field {@code i}. */
    public void changed(B be, long mask) {
        if (mask != 0) {
            long before = since(be);
            if ((before | mask) != before) {
                moved.put(be, before | mask);
            }
        }
    }

    /** The fields to send right after {@code be}'s chunk data: every field the host changed so far. */
    public long since(B be) {
        Long mask = moved.get(be);
        return mask == null ? 0 : mask;
    }

    /** Drops the block entities that left the world. */
    public void forget(Predicate<B> gone) {
        moved.removeIf((be, mask) -> gone.test(be));
    }
}
