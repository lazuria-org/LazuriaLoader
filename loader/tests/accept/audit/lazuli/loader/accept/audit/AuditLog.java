package lazuli.loader.accept.audit;

import java.util.HashSet;
import java.util.Set;

/**
 * Where the audit's Mixin ({@link MixinPatch}) reports a step that failed, in the game's JVM: one
 * {@code AUDIT} line on standard output per failing part, Mixin's message as the reason. A part that
 * fails in several steps is reported once; the accessor generation that fails only because an
 * accessor's target was not found is not reported again.
 */
public final class AuditLog {
    private static final Set<String> SEEN = new HashSet<>();
    private static boolean accessorFailed;

    private AuditLog() {
    }

    public static synchronized void failed(Object part, String step, Throwable error) {
        boolean own = step.equals("prepare") || step.equals("preInject") || step.equals("inject")
                || step.equals("postInject") || step.equals("locate") || step.equals("validate");
        accessorFailed |= step.equals("locate") || step.equals("validate");
        String message = String.valueOf(error.getMessage()).replace('\n', ' ').replace('\t', ' ');
        if (step.equals("applyAccessors") && accessorFailed && message.contains("NullPointerException")) {
            return;
        }
        if (!SEEN.add(System.identityHashCode(part) + (own ? "" : step))) {
            return;
        }
        System.out.println("AUDIT\t" + (own ? "part" : "mixin") + "\t" + step + "\t" + error.getClass().getSimpleName()
                + "\t" + message);
    }
}
