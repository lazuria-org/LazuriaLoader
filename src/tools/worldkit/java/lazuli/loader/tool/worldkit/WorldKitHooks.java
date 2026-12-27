package lazuli.loader.tool.worldkit;

import java.util.Map;
import java.util.function.Predicate;
import lazuli.loader.spi.Diagnostics;
import lazuli.loader.spi.Environment;

/** What the adapter calls in the game-linked half; implemented there, named here only. */
public interface WorldKitHooks {
    /**
     * Called once at client start.
     *
     * @param owners class name (dotted, runtime names) to the file name of the archive whose copy the
     *     game loads; game classes map to {@code game}, or {@code game<archive} when an archive replaces them
     * @param gameClass whether a dotted runtime class name is a base-game class
     */
    void started(Environment environment, Diagnostics diagnostics, Map<String, String> owners,
            Predicate<String> gameClass, Object minecraft);

    /** Called once per client tick, after the vanilla tick. */
    void tick(Object minecraft);
}
