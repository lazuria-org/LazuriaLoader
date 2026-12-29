package lazuria.multiplayer.modcode;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** How often a guest gained each statistic on this host, by its number (rule {@code guest.own-statistics}). */
public final class GainedStats {
    private final Map<Integer, Integer> counts = new TreeMap<>();
    /** What was gained since {@link #begin}, each with the count before (null for none), or null outside. */
    private List<Object[]> since;

    public void gain(int id, int amount) {
        Integer before = counts.get(id);
        if (since != null) {
            since.add(new Object[] {id, before});
        }
        counts.put(id, (before == null ? 0 : before) + amount);
    }

    /** Whether it was gained at all: an achievement counts from its first time on. */
    public boolean has(int id) {
        return counts.containsKey(id);
    }

    public int count(int id) {
        return counts.getOrDefault(id, 0);
    }

    public Map<Integer, Integer> all() {
        return counts;
    }

    /** From here on what is gained may be taken back. */
    public void begin() {
        since = new ArrayList<>();
    }

    /** The end of what {@link #begin} began: with {@code keep} it stays gained, else it never was. */
    public void end(boolean keep) {
        for (int i = since == null || keep ? -1 : since.size() - 1; i >= 0; i--) {
            Object[] each = since.get(i);
            if (each[1] == null) {
                counts.remove(each[0]);
            } else {
                counts.put((Integer) each[0], (Integer) each[1]);
            }
        }
        since = null;
    }
}
