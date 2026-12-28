package lazuria.tests.accept;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

/** A trace written at every tick, kept as what changed: a fact's value at a tick, or the values it had around one. */
final class TraceHistory {
    /** Each fact's changes: the tick, and the value from it on ({@code null}: the fact is gone). */
    private final Map<String, TreeMap<Integer, String>> facts = new HashMap<>();
    int last = -1;

    TraceHistory(Path trace) throws IOException {
        Map<String, Integer> seen = new HashMap<>();
        int tick = Integer.MIN_VALUE;
        try (BufferedReader in = Files.newBufferedReader(trace, StandardCharsets.UTF_8)) {
            for (String line; (line = in.readLine()) != null;) {
                int space = line.indexOf(' ');
                int eq = line.indexOf('=', space);
                if (space < 0 || eq < 0) {
                    continue;
                }
                int at = Integer.parseInt(line.substring(0, space));
                if (at != tick) {
                    gone(seen, tick, at);
                    tick = at;
                }
                String key = line.substring(space + 1, eq).trim();
                String value = line.substring(eq + 1);
                TreeMap<Integer, String> changes = facts.computeIfAbsent(key, k -> new TreeMap<>());
                if (changes.isEmpty() || !value.equals(changes.lastEntry().getValue())) {
                    changes.put(at, value);
                }
                seen.put(key, at);
            }
        }
        gone(seen, tick, tick); // the last tick's too: a stack used up there was told as lost
        last = tick;
    }

    /** What the tick {@code tick} no longer showed is gone from it on. */
    private void gone(Map<String, Integer> seen, int tick, int next) {
        List<String> left = new ArrayList<>();
        for (Map.Entry<String, Integer> fact : seen.entrySet()) {
            if (fact.getValue() < tick) {
                facts.get(fact.getKey()).put(tick, null);
                left.add(fact.getKey());
            }
        }
        left.forEach(seen::remove);
    }

    /** Each value {@code from} reads {@code to}. */
    void renamed(String from, String to) {
        facts.values().forEach(changes -> changes.replaceAll((tick, value) -> from.equals(value) ? to : value));
    }

    String at(String key, int tick) {
        TreeMap<Integer, String> changes = facts.get(key);
        Map.Entry<Integer, String> change = changes == null ? null : changes.floorEntry(tick);
        return change == null ? null : change.getValue();
    }

    /** Whether the fact had that value ({@code null}: was not there) at a tick of {@code from} to {@code to}. */
    boolean had(String key, String value, int from, int to) {
        if (java.util.Objects.equals(at(key, from), value)) {
            return true;
        }
        TreeMap<Integer, String> changes = facts.get(key);
        return changes != null && from < to && changes.subMap(from, false, to, true).containsValue(value);
    }

    /** Each fact there at the tick. */
    Map<String, String> all(int tick) {
        Map<String, String> out = new TreeMap<>();
        for (String key : new TreeSet<>(facts.keySet())) {
            String value = at(key, tick);
            if (value != null) {
                out.put(key, value);
            }
        }
        return out;
    }
}
