package lazuria.multiplayer.modcode;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;
import lazuria.multiplayer.rules.WeakIdentities;

/**
 * Mod code the host calls on its own, for its sync, where single player would not call it then (a block
 * entity's save code every few ticks, not at chunk save): one that throws fails only its own call, never the
 * hosting tick or other players. A call's first failure is tried again at the next tick, unlogged: a block
 * entity the host saves in the tick it was placed, before the world ticked it once (a BuildCraft engine makes
 * its engine there), saves then, as single player only saves after ticks. A call that fails again (a block entity
 * at its place, say) is logged once and tried again after {@link #BACKOFF} ticks; meanwhile the caller does what
 * it would without the call.
 */
public final class ModFaults {
    /**
     * Ticks a call that failed again waits before it is tried again (5 s); guests see nothing of it until the
     * sync's next try.
     */
    public static final long BACKOFF = 100;
    private static final class Failure {
        long retry;
        boolean logged;
    }

    private final Map<String, Failure> names = new HashMap<>();
    private final WeakIdentities<Object, Failure> objects = new WeakIdentities<>();
    /** The causes a guest's message failed of that the log told, and the most it tells. */
    private final Set<String> messages = new HashSet<>();
    private static final int CAUSES = 200;
    private final Consumer<String> log;

    public ModFaults(Consumer<String> log) {
        this.log = log;
    }

    /** Channels are named. A machine can be replaced at the same place, or have a twin in another dimension. */
    private Failure failure(Object key) {
        return key instanceof String ? names.get(key) : objects.get(key);
    }

    public <T> T call(Object key, String what, long now, Supplier<T> call) {
        return call(key, () -> what, now, call);
    }

    /** A successful save need not build a log line, or leave any record of its subject. */
    public <T> T call(Object key, Supplier<String> what, long now, Supplier<T> call) {
        Failure fault = failure(key);
        if (fault != null && now < fault.retry) {
            return null;
        }
        try {
            T out = call.get();
            if (fault != null) {
                forget(key);
            }
            return out;
        } catch (RuntimeException | LinkageError | StackOverflowError error) {
            if (fault == null) {
                fault = new Failure();
                if (key instanceof String) {
                    names.put((String) key, fault);
                } else {
                    objects.put(key, fault);
                }
            }
            if (fault.retry == 0) {
                fault.retry = now + 1;
                return null;
            }
            fault.retry = now + BACKOFF;
            if (!fault.logged) {
                fault.logged = true;
                log.accept(what.get() + " failed, left out of the sync (logged once, tried again every " + BACKOFF / 20
                        + " s): " + error);
            }
            return null;
        }
    }

    /**
     * What a guest's message has a mod do (rule {@code faults.message-alone}): one that throws fails alone, and the next is
     * read, whoever sent it. With a wait after a failure, one guest that sent nonsense kept every guest's keys and buttons
     * of that mod from the host. Each cause is logged once.
     */
    public void message(String what, Runnable call) {
        try {
            call.run();
        } catch (RuntimeException | LinkageError | StackOverflowError error) {
            StackTraceElement[] at = error.getStackTrace();
            if (messages.size() < CAUSES && messages.add(what + error.getClass().getName() + (at.length == 0 ? "" : at[0]))) {
                log.accept(what + " failed at a guest's message, left at that (logged once): " + error);
            }
        }
    }

    /** Whether the call of {@code key} failed once at tick {@code now} and is tried again at the next tick. */
    public boolean retriesNext(Object key, long now) {
        Failure fault = failure(key);
        return fault != null && fault.retry == now + 1;
    }

    /** A recovered subject still gets only one log line in its lifetime. */
    public void forget(Object key) {
        Failure fault = failure(key);
        if (fault != null && fault.logged) {
            fault.retry = 0;
        } else if (key instanceof String) {
            names.remove(key);
        } else {
            objects.remove(key);
        }
    }
}
