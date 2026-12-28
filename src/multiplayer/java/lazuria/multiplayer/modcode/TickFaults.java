package lazuria.multiplayer.modcode;

import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * A mod's block entity or entity that throws in its tick (rule {@code faults.tick-isolated}). In single player that ends
 * one player's game; on a host it ended everybody's, and any player could do it: a Railcraft item unloader taken aboard an
 * airship stopped the server. It is left out for {@link #WAIT} ticks and tried again. The log tells of each class and
 * cause once, with its stack, and when what failed runs again or is gone.
 */
public final class TickFaults {
    /** Ticks a failed one waits before it is tried again (5 s). */
    public static final long WAIT = 100;
    /** In each line that tells of a failure: what a play looks for in a host's log. */
    public static final String MARK = " failed in its tick, left out for 5 s at a time: ";
    private static final int FRAMES = 14;
    private final Map<Object, Fault> faults = new IdentityHashMap<>();
    private final Set<String> told = new HashSet<>();
    private final Consumer<String> log;
    private final Predicate<Object> gone;
    private long looked;

    private static final class Fault {
        private final String what;
        private long until;
        private boolean said;

        private Fault(String what) {
            this.what = what;
        }
    }

    /** {@code gone}: whether something that failed is no longer in the world. */
    public TickFaults(Consumer<String> log, Predicate<Object> gone) {
        this.log = log;
        this.gone = gone;
    }

    /** Runs the tick of {@code ticking}, named by {@code what} when it fails, unless it failed a moment ago. */
    public void run(Object ticking, java.util.function.Supplier<String> what, long now, Runnable tick) {
        if (!faults.isEmpty() && now >= looked + WAIT) {
            looked = now;
            forget();
        }
        Fault fault = faults.isEmpty() ? null : faults.get(ticking);
        if (fault != null && now < fault.until) {
            return;
        }
        try {
            tick.run();
        } catch (Throwable error) {
            if (error instanceof VirtualMachineError && !(error instanceof StackOverflowError)
                    || error instanceof ThreadDeath) {
                throw error; // out of memory: nothing here can go on
            }
            failed(ticking, fault == null ? new Fault(what.get()) : fault, now, error);
            return;
        }
        if (fault != null) {
            faults.remove(ticking);
            if (fault.said) {
                log.accept(fault.what + " runs again");
            }
        }
    }

    private void failed(Object ticking, Fault fault, long now, Throwable error) {
        fault.until = now + WAIT;
        faults.put(ticking, fault);
        StackTraceElement[] stack = error.getStackTrace();
        String kind = ticking.getClass().getName() + " " + error.getClass().getName();
        // thrown often, Java leaves the stack out: the same cause, seen before
        if (stack.length == 0 && told.contains(kind) || !told.add(kind + (stack.length == 0 ? "" : " " + stack[0]))) {
            return;
        }
        told.add(kind);
        fault.said = true;
        StringBuilder out = new StringBuilder(fault.what).append(MARK).append(error);
        for (int i = 0; i < stack.length && i < FRAMES; i++) {
            out.append("\n\tat ").append(stack[i]);
        }
        log.accept(out.toString());
    }

    private void forget() {
        for (Iterator<Map.Entry<Object, Fault>> all = faults.entrySet().iterator(); all.hasNext();) {
            Map.Entry<Object, Fault> one = all.next();
            Fault fault = one.getValue();
            if (gone.test(one.getKey())) {
                all.remove();
                if (fault.said) {
                    log.accept(fault.what + " is gone");
                }
            }
        }
    }
}
