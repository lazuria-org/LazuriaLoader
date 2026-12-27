package lazuria.tests.accept;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * One record of a proof trace ({@code host.trace}): the world time, the hash of the blocks in the trace box,
 * each block entity's save-data hash by place, and each player's inventory by name, as one client's world
 * shows them.
 */
record TraceRecord(String label, long time, String blocks, Map<String, String> blockEntities,
        Map<String, String> inventories, List<String> conservation) {

    static List<TraceRecord> read(Path file) throws IOException {
        List<TraceRecord> records = new ArrayList<>();
        if (!Files.exists(file)) {
            return records;
        }
        String label = null;
        long time = 0;
        String blocks = "";
        Map<String, String> entities = new TreeMap<>();
        Map<String, String> inventories = new TreeMap<>();
        List<String> conservation = new ArrayList<>();
        for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
            String[] w = line.split(" ");
            switch (w[0]) {
                case "T" -> {
                    if (label != null) {
                        records.add(new TraceRecord(label, time, blocks, entities, inventories, conservation));
                    }
                    int at = line.lastIndexOf(" time ");
                    label = line.substring(2, at);
                    time = Long.parseLong(line.substring(at + 6).split(" ")[0]);
                    blocks = "";
                    entities = new TreeMap<>();
                    inventories = new TreeMap<>();
                    conservation = new ArrayList<>();
                }
                case "B" -> blocks = w[1];
                case "E" -> entities.put(w[1] + " " + w[2] + " " + w[3], w[4]);
                case "P" -> inventories.put(w[1], String.join(" ", List.of(w).subList(5, w.length)));
                case "C", "S" -> conservation.add(line);
                default -> {
                    // rotation and vitals, other entities and chunk sends are not compared
                }
            }
        }
        if (label != null) {
            records.add(new TraceRecord(label, time, blocks, entities, inventories, conservation));
        }
        return records;
    }

    /** The first record at or after {@code time} that shows {@code player}, else the last record that shows it. */
    static TraceRecord nearest(List<TraceRecord> records, long time, String player) {
        TraceRecord last = null;
        for (TraceRecord record : records) {
            if (!record.inventories.containsKey(player)) {
                continue;
            }
            if (record.time >= time) {
                return record;
            }
            last = record;
        }
        return last;
    }

    /**
     * The host record a guest's record {@code seen} is compared with, once the host's world held still around it:
     * the first record at or after {@code seen}'s time, when it and each record back to the last one at least
     * {@code lag} ticks before {@code seen} agree by {@code same}. A change the host made in that window may not have
     * reached the guest yet, so no record is settled for {@code seen} and this answers {@code null}.
     */
    static TraceRecord settled(List<TraceRecord> records, TraceRecord seen, String player, long lag,
            java.util.function.BiPredicate<TraceRecord, TraceRecord> same) {
        TraceRecord before = null;
        List<TraceRecord> window = new ArrayList<>();
        for (TraceRecord record : records) {
            if (!record.inventories.containsKey(player)) {
                continue;
            }
            if (record.time <= seen.time - lag) {
                before = record;
                window.clear();
            } else {
                window.add(record);
                if (record.time >= seen.time) {
                    break;
                }
            }
        }
        if (before == null || window.isEmpty() || window.get(window.size() - 1).time < seen.time) {
            return null;
        }
        for (TraceRecord record : window) {
            if (!same.test(before, record)) {
                return null;
            }
        }
        return window.get(window.size() - 1);
    }

    /** One record of {@code records} with {@code label}, or {@code null}. */
    static TraceRecord labelled(List<TraceRecord> records, String label) {
        return records.stream().filter(r -> r.label.equals(label)).findFirst().orElse(null);
    }
}
