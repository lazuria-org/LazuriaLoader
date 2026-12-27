package lazuria.mods.bridge125.translate;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.objectweb.asm.Label;

/**
 * The code of one method that catches a missing class: what a 1.2.5 mod wraps around a call into a mod it may
 * lack (Tube Stuff's IC2 recycler blacklist). There the JVM's own {@code NoClassDefFoundError} is the answer, as
 * 1.2.5's would be without that mod, so a class nothing has named is no finding.
 */
final class CatchGuards {
    private static final Set<String> CATCHES = new HashSet<>(Arrays.asList("java/lang/Throwable", "java/lang/Error",
            "java/lang/LinkageError", "java/lang/NoClassDefFoundError"));
    private final Map<Label, Integer> marks = new HashMap<>();
    private int depth;

    /** Notes a try block, when what it catches covers a missing class. */
    void tried(Label start, Label end, String caught) {
        if (caught != null && CATCHES.contains(caught)) {
            marks.merge(start, 1, Integer::sum);
            marks.merge(end, -1, Integer::sum);
        }
    }

    /** Moves past a label of the method's code. */
    void reached(Label label) {
        depth += marks.getOrDefault(label, 0);
    }

    /** Whether the code reached is inside such a try block. */
    boolean inside() {
        return depth > 0;
    }
}
