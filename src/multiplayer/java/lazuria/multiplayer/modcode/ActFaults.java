package lazuria.multiplayer.modcode;

import java.util.HashSet;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * A mod's code that throws in what a guest did: a click on its block, a dig, a use of its item (rule
 * {@code faults.act-isolated}). In single player that ends the game; the official server's network loop, which knows no
 * mods, ends the connection. The guest stays instead, the act is left where the error left it, and the log tells of each
 * cause once, with its stack: the mod it names is what an owner of a host has to know.
 */
public final class ActFaults {
    /** In each line that tells of one: what a play looks for in a host's log. */
    public static final String MARK = " failed in what a guest did, left at that: ";
    /** The same of a joined client's mods, at what its host told. */
    public static final String HEARD = " failed at what the host told, left at that: ";
    private static final int FRAMES = 20;
    private final String mark;
    private final Set<String> told = new HashSet<>();
    private final Consumer<String> log;
    private final Predicate<String> mods;

    /** {@code mods}: whether a class of that name is a mod's. */
    public ActFaults(Consumer<String> log, Predicate<String> mods) {
        this(log, mods, MARK);
    }

    public ActFaults(Consumer<String> log, Predicate<String> mods, String mark) {
        this.mark = mark;
        this.log = log;
        this.mods = mods;
    }

    /**
     * Whether the error is a mod's and is left at that: a mod's class is among what ran since {@code from}, the class that
     * hands the host what a guest sent. What is under that is the host's own tick.
     */
    public boolean left(String guest, String from, Throwable error) {
        if (error instanceof VirtualMachineError && !(error instanceof StackOverflowError) || error instanceof ThreadDeath) {
            return false; // nothing here can go on
        }
        StackTraceElement[] stack = error.getStackTrace();
        String mod = null;
        for (int i = 0; i < stack.length && mod == null && !stack[i].getClassName().equals(from); i++) {
            mod = mods.test(stack[i].getClassName()) ? stack[i].getClassName() : null;
        }
        if (mod == null) {
            return false;
        }
        if (told.add(error.getClass().getName() + ' ' + stack[0])) {
            StringBuilder out = new StringBuilder(mod).append(mark).append(guest).append(": ").append(error);
            for (int i = 0; i < stack.length && i < FRAMES; i++) {
                out.append("\n\tat ").append(stack[i]);
            }
            log.accept(out.toString());
        }
        return true;
    }
}
