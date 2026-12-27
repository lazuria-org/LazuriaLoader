package lazuli.loader.adapter.host;

/**
 * What a guest's move packet is, in the official server's order of checks: a riding player's move
 * first (a riding client sends its motion as x and z, with y and stance both {@link #RIDER_INPUT},
 * so a stance test would read 0 and kick it), then a move without a place, then the stance, then the
 * place's bounds. Rule {@code motion.checks}.
 */
public final class MoveChecks {
    /** The y and stance a riding client sends with its motion. */
    public static final double RIDER_INPUT = -999.0;

    /** What the host does with a move. */
    public enum Verdict {
        /** The player rides: its look, its tick, and rider input as its motion; no place. */
        RIDE,
        /** No place to take (none sent, or a rider's input just after leaving its vehicle): the look and the tick. */
        LOOK,
        /** A place to take, after the speed check. */
        PLACE,
        ILLEGAL_STANCE,
        ILLEGAL_POSITION
    }

    private MoveChecks() {
    }

    /** True when a move carries a rider's motion, not a place. */
    public static boolean riderInput(boolean hasPosition, double feet, double stance) {
        return hasPosition && feet == RIDER_INPUT && stance == RIDER_INPUT;
    }

    public static Verdict judge(boolean riding, boolean sleeping, boolean hasPosition, double x, double feet,
            double stance, double z) {
        if (riding) {
            return Verdict.RIDE;
        }
        if (!hasPosition || riderInput(hasPosition, feet, stance)) {
            return Verdict.LOOK;
        }
        double height = stance - feet;
        if (!sleeping && (height > 1.65 || height < 0.1)) {
            return Verdict.ILLEGAL_STANCE;
        }
        if (!finite(x) || !finite(feet) || !finite(stance) || !finite(z) || Math.abs(x) > 3.2E7
                || Math.abs(z) > 3.2E7) {
            return Verdict.ILLEGAL_POSITION;
        }
        return Verdict.PLACE;
    }

    private static boolean finite(double v) {
        return !Double.isNaN(v) && !Double.isInfinite(v);
    }
}
