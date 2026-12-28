package lazuria.multiplayer.rules;

import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * The things a creature saves, by name, as those who see it know them (rule {@code entities.creature-state}): which of them
 * are to be told now.
 */
public final class ToldThings {
    private Map<String, byte[]> told = new HashMap<>();
    private boolean all;

    /**
     * The names of what differs from what was told; from now on all of {@code now} counts as told. All of them at the first
     * look, after {@link #forget}, and once one that was told is saved no more, for only a {@link #tellsAll} message says that.
     */
    public Set<String> look(Map<String, byte[]> now) {
        all = told.isEmpty() ? !now.isEmpty() : !now.keySet().containsAll(told.keySet());
        Set<String> out = new LinkedHashSet<>();
        for (Map.Entry<String, byte[]> thing : now.entrySet()) {
            if (all || !Arrays.equals(thing.getValue(), told.get(thing.getKey()))) {
                out.add(thing.getKey());
            }
        }
        told = new HashMap<>(now);
        return out;
    }

    /** Whether the last look named all there is: what is not among it is gone. */
    public boolean tellsAll() {
        return all;
    }

    /** They may know it wrongly: the next look names all. */
    public void forget() {
        told.clear();
    }
}
