package lazuria.multiplayer.modcode;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;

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
    private final Map<Object, Long> retryAt = new HashMap<>();
    private final Set<Object> logged = new HashSet<>();
    private final Set<Object> failedOnce = new HashSet<>();
    private final Consumer<String> log;

    public ModFaults(Consumer<String> log) {
        this.log = log;
    }

    /**
     * The call's result, or {@code null} when it threw (now, or within its back-off): {@code what} names it
     * in the one log line a {@code key} gets.
     */
    public <T> T call(Object key, String what, long now, Supplier<T> call) {
        Long at = retryAt.get(key);
        if (at != null && now < at) {
            return null;
        }
        try {
            T out = call.get();
            retryAt.remove(key);
            failedOnce.remove(key);
            return out;
        } catch (RuntimeException | LinkageError | StackOverflowError error) {
            if (failedOnce.add(key)) {
                retryAt.put(key, now + 1);
                return null;
            }
            retryAt.put(key, now + BACKOFF);
            if (logged.add(key)) {
                log.accept(what + " failed, left out of the sync (logged once, tried again every " + BACKOFF / 20
                        + " s): " + error);
            }
            return null;
        }
    }

    /** Whether the call of {@code key} failed once at tick {@code now} and is tried again at the next tick. */
    public boolean retriesNext(Object key, long now) {
        Long at = retryAt.get(key);
        return at != null && at == now + 1;
    }

    /** Forgets a key whose subject is gone (a block entity removed). */
    public void forget(Object key) {
        retryAt.remove(key);
        failedOnce.remove(key);
    }
}
