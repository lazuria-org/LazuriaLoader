package lazuria.multiplayer.rules;

import java.util.function.Consumer;
import java.util.function.Predicate;

/** A crowded phase must not give every turn to the first machines in the world's list. */
public final class FieldTurns {
    private final int[] next;
    private final int budget;

    public FieldTurns(int phases, int budget) {
        this.next = new int[phases];
        this.budget = budget;
    }

    /** Remember a position only. The next snapshot can be shorter, and must be free to lose any machine. */
    public <T> void visit(Object[] machines, int phase, boolean rotate, Class<T> type,
            Predicate<T> eligible, Consumer<T> compare) {
        int at = next[phase] < machines.length && rotate ? next[phase] : 0;
        next[phase] = 0;
        int left = budget;
        for (int i = 0; i < machines.length; i++) {
            Object machine = machines[at];
            if ((System.identityHashCode(machine) & 0x7fffffff) % next.length == phase && eligible.test(type.cast(machine))) {
                if (left-- == 0) {
                    next[phase] = at;
                    break;
                }
                compare.accept(type.cast(machine));
            }
            if (++at == machines.length) {
                at = 0;
            }
        }
    }
}
