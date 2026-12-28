package lazuria.mods.patches.drawing;

import java.util.HashSet;
import java.util.Set;
import lazuria.api.Diagnostics;
import lazuria.api.Severity;

/** What the log says of a drawing that threw: once for each cause, with its stack. */
final class FaultLines {
    private static final int FRAMES = 14;
    private final Set<String> told = new HashSet<>();
    private final Diagnostics diagnostics;

    FaultLines(Diagnostics diagnostics) {
        this.diagnostics = diagnostics;
    }

    void tell(Class<?> of, String what, Throwable error) {
        StackTraceElement[] stack = error.getStackTrace();
        String kind = of.getName() + " " + error.getClass().getName();
        if (stack.length == 0 && told.contains(kind) || !told.add(kind + (stack.length == 0 ? "" : " " + stack[0]))) {
            return; // thrown often, Java leaves the stack out: the same cause
        }
        told.add(kind);
        StringBuilder out = new StringBuilder(what).append(error);
        for (int i = 0; i < stack.length && i < FRAMES; i++) {
            out.append("\n\tat ").append(stack[i]);
        }
        diagnostics.log(Severity.WARNING, out.toString());
        System.out.println("[lazuria-loader] " + out); // where the game's own errors go, too
    }
}
