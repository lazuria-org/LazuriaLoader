package lazuli.loader.adapter.host;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Mod code the host calls on its own, for its sync, where single player would not call it then (a block
 * entity's save code every few ticks, not at chunk save): one that throws fails only its own call, never the
 * hosting tick or other players. Each failing call (a block entity at its place, say) is logged once and
 * tried again after {@link #BACKOFF} ticks; meanwhile the caller does what it would without the call.
 */
public final class ModFaults {
    /**
     * Ticks a failed call waits before it is tried again (5 s): a BuildCraft engine's save works after its
     * first tick, and guests see nothing of it until the sync's next try.
     */
    public static final long BACKOFF = 100;
    private final Map<Object, Long> retryAt = new HashMap<>();
    private final Set<Object> logged = new HashSet<>();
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
            return out;
        } catch (RuntimeException | LinkageError | StackOverflowError error) {
            retryAt.put(key, now + BACKOFF);
            if (logged.add(key)) {
                log.accept(what + " failed, left out of the sync (logged once, tried again every " + BACKOFF / 20
                        + " s): " + error);
            }
            return null;
        }
    }

    /** Forgets a key whose subject is gone (a block entity removed). */
    public void forget(Object key) {
        retryAt.remove(key);
    }
}
