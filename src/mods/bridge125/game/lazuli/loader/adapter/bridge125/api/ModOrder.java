package lazuli.loader.adapter.bridge125.api;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/**
 * The order Forge 1.2.5's mod loader starts ModLoader mods in, from each mod's {@code getPriorities()}
 * ({@code after:mod_Forestry;before:mod_X}, {@code required-} forms alike, {@code after:*} for last): a mod starts
 * after the mods it names after and before those it names before, every mod without a {@code *} between the
 * {@code before:*} mods and the {@code after:*} mods. Forge builds a graph of these rules over four markers and the
 * mods in discovery order and reads it depth first from the end, the earliest discovered first at each step; ties
 * fall as that walk leaves them (Railcraft, after Forestry, starts after it, but also after BuildCraft's Silicon,
 * which names nothing). A name no mod has is no rule; a malformed entry is left out.
 */
final class ModOrder {
    /** The four markers' places: before all, before, after all, after. Mods follow from {@link #MARKERS}. */
    private static final int BEFORE_ALL = 0;
    private static final int BEFORE = 1;
    private static final int AFTER_ALL = 2;
    private static final int AFTER = 3;
    private static final int MARKERS = 4;

    private ModOrder() {
    }

    /** The mods' start order: {@code names} (class simple names) and {@code priorities} in discovery order. */
    static List<Integer> of(List<String> names, List<String> priorities) {
        int count = MARKERS + names.size();
        List<TreeSet<Integer>> earlier = new ArrayList<>(); // for each node, the nodes that must come before it
        for (int n = 0; n < count; n++) {
            earlier.add(new TreeSet<Integer>());
        }
        Map<String, Integer> byName = new HashMap<>();
        for (int m = 0; m < names.size(); m++) {
            byName.put(names.get(m), MARKERS + m);
        }
        earlier.get(AFTER).add(BEFORE);
        earlier.get(BEFORE).add(BEFORE_ALL);
        earlier.get(AFTER_ALL).add(AFTER);
        for (int m = 0; m < names.size(); m++) {
            int mod = MARKERS + m;
            boolean placedAfter = false;
            boolean placedBefore = false;
            for (String[] rule : rules(priorities.get(m))) {
                boolean after = rule[0].endsWith("after");
                boolean all = rule[1].equals("*");
                Integer other = byName.get(rule[1]);
                placedAfter |= after || all;
                placedBefore |= !after || all;
                if (after && all) {
                    earlier.get(AFTER_ALL).add(mod);
                    earlier.get(mod).add(AFTER);
                } else if (all) {
                    earlier.get(mod).add(BEFORE_ALL);
                    earlier.get(BEFORE).add(mod);
                } else if (after) {
                    earlier.get(mod).add(BEFORE);
                    if (other != null) {
                        earlier.get(mod).add(other);
                    }
                } else {
                    earlier.get(AFTER).add(mod);
                    if (other != null) {
                        earlier.get(other).add(mod);
                    }
                }
            }
            if (!placedAfter) {
                earlier.get(mod).add(BEFORE);
            }
            if (!placedBefore) {
                earlier.get(AFTER).add(mod);
            }
        }
        List<Integer> order = new ArrayList<>();
        int[] state = new int[count]; // 0 unseen, 1 on the walk, 2 placed
        for (int n = 0; n < count; n++) {
            place(n, earlier, state, order);
        }
        List<Integer> mods = new ArrayList<>();
        for (int n : order) {
            if (n >= MARKERS) {
                mods.add(n - MARKERS);
            }
        }
        return mods;
    }

    /** Places what must come before {@code node}, earliest discovered first, then the node. */
    private static void place(int node, List<TreeSet<Integer>> earlier, int[] state, List<Integer> order) {
        if (state[node] == 2) {
            return;
        }
        if (state[node] == 1) {
            throw new IllegalStateException("1.2.5 bridge: the mods' priorities make a cycle");
        }
        state[node] = 1;
        for (int before : earlier.get(node)) {
            place(before, earlier, state, order);
        }
        state[node] = 2;
        order.add(node);
    }

    /** A priorities string's rules, {@code {after|before, name}}; a required {@code *} or another word is none. */
    static List<String[]> rules(String priorities) {
        List<String[]> out = new ArrayList<>();
        for (String entry : priorities == null ? new String[0] : priorities.split(";")) {
            String[] parts = entry.split(":");
            if (entry.isEmpty() || parts.length < 2) {
                continue;
            }
            boolean required = parts[0].startsWith("required-");
            String kind = required ? parts[0].substring("required-".length()) : parts[0];
            if ((kind.equals("after") || kind.equals("before")) && !(required && parts[1].trim().equals("*"))) {
                out.add(new String[] {kind, parts[1]});
            }
        }
        return out;
    }
}
