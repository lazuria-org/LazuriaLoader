package lazuria.multiplayer.rules;

import java.util.HashSet;
import java.util.Set;
import java.util.function.Consumer;
import lazuria.multiplayer.modcode.ModFaults;

/**
 * A guest's death through the player class's own death code, where mods hook in (PlayerAPI's player
 * bases): a mod's part that throws must not leave the guest half-dead, its items held by a dead player
 * the respawn then throws away. The exception goes no further than the death (a mob's hit in the world's
 * tick would end the tick), is logged once per place it came from, as {@link ModFaults} logs, and the
 * game's own part of the death the throw skipped is completed. Rule {@code death.completed}.
 */
public final class DeathFaults {
    private final Set<String> logged = new HashSet<>();
    private final Consumer<String> log;

    public DeathFaults(Consumer<String> log) {
        this.log = log;
    }

    /** Runs {@code death}; when it throws, logs it once by its origin and runs {@code complete}. True when it threw. */
    public boolean die(String who, Runnable death, Runnable complete) {
        try {
            death.run();
            return false;
        } catch (RuntimeException | LinkageError | StackOverflowError error) {
            StackTraceElement[] at = error.getStackTrace();
            String origin = error.getClass().getName() + (at.length > 0 ? " at " + at[0] : "");
            if (logged.add(origin)) {
                log.accept("the death code of " + who + " threw (logged once; the death is completed): " + error
                        + (at.length > 0 ? " at " + at[0] : ""));
            }
            complete.run();
            return true;
        }
    }
}
