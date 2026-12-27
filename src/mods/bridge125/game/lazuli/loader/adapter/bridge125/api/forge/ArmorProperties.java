package lazuli.loader.adapter.bridge125.api.forge;

/**
 * Forge 1.2.5's share of a hit one armor piece takes ({@link ISpecialArmor}): pieces of a higher
 * {@code Priority} take theirs first, each its {@code AbsorbRatio} of the damage left, at most
 * {@code AbsorbMax} (in Forge's units, 25 to a half heart); {@code Slot} is the piece's armor slot. The
 * bridge's {@code api/era/Armors} applies them.
 */
public class ArmorProperties implements Comparable<ArmorProperties> {
    public int Priority;
    public int AbsorbMax;
    public double AbsorbRatio;
    public int Slot;

    public ArmorProperties(int priority, double ratio, int max) {
        Priority = priority;
        AbsorbRatio = ratio;
        AbsorbMax = max;
    }

    /** Higher priority first; within one, the piece that reaches its most soonest first. */
    @Override
    public int compareTo(ArmorProperties other) {
        if (other.Priority != Priority) {
            return other.Priority - Priority;
        }
        return Double.compare(reach(), other.reach());
    }

    /** The damage at which the piece takes its most, or 0 for a piece that takes nothing. */
    private double reach() {
        return AbsorbRatio == 0 ? 0 : AbsorbMax * 100.0 / AbsorbRatio;
    }

    public ArmorProperties copy() {
        ArmorProperties copy = new ArmorProperties(Priority, AbsorbRatio, AbsorbMax);
        copy.Slot = Slot;
        return copy;
    }

    @Override
    public String toString() {
        return String.format("%d, %d, %f, %d", Priority, AbsorbMax, AbsorbRatio, AbsorbMax == 0 ? 0 : (int) reach());
    }
}
