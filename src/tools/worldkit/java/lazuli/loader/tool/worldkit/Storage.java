package lazuli.loader.tool.worldkit;

import java.util.Set;

/**
 * Which containers a museum plot fills with its archive's items: storage, not machines. A machine's slots
 * have roles (an IC2 generator's top slot charges and its bottom one burns, an armor stand's slots hold
 * armor), and a machine that ticks works on whatever it is given.
 */
public final class Storage {
    /** A chest's slots: the least a container holds to count as storage. */
    public static final int CHEST = 27;

    private Storage() {
    }

    /**
     * Whether a container of {@code size} slots is storage: at least a chest's slots, and its class (up to
     * the game's block entity class) overrides none of the block entity's no-argument methods ({@code base})
     * that a chest leaves alone ({@code chest}): it does on its own tick no more than a chest does.
     * {@code declared} holds the no-argument methods its classes declare.
     */
    public static boolean fills(int size, Set<String> declared, Set<String> base, Set<String> chest) {
        if (size < CHEST) {
            return false;
        }
        for (String name : declared) {
            if (base.contains(name) && !chest.contains(name)) {
                return false;
            }
        }
        return true;
    }
}
