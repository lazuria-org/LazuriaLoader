package lazuli.loader.accept;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;

/**
 * Compares the bridge's trace of an oracle case with the original's, sample by sample and fact by fact. The original
 * plays each case twice with the same seed: a fact that differs between its own two runs is what the original game
 * itself leaves to chance there (its world random also serves weather, mob spawns and random block ticks, which
 * neither game shares with the other), and is not compared but reported. So are facts a case names with
 * {@code tolerate REGEX # why}. Every other fact must be equal, at the same tick.
 */
final class TraceCompare {
    /** A trace: tick, then {@code <what> <where> <path>} to its value. */
    private final Map<Integer, Map<String, String>> oracle;
    private final Map<Integer, Map<String, String>> again;
    private final Map<Integer, Map<String, String>> bridge;
    private final List<Pattern> tolerated = new ArrayList<>();
    final Set<String> random = new TreeSet<>();
    final List<String> differences = new ArrayList<>();
    int firstTick = -1;

    TraceCompare(Path oracle, Path again, Path bridge, Path caseFile) throws IOException {
        this.oracle = read(oracle);
        this.again = read(again);
        this.bridge = read(bridge);
        for (String line : Files.readAllLines(caseFile, StandardCharsets.UTF_8)) {
            if (line.startsWith("tolerate ")) {
                String regex = line.substring(9);
                tolerated.add(Pattern.compile((regex.contains(" #") ? regex.substring(0, regex.indexOf(" #")) : regex)
                        .trim()));
            }
        }
        for (Integer tick : union(this.oracle.keySet(), this.again.keySet())) {
            Map<String, String> a = this.oracle.getOrDefault(tick, Map.of());
            Map<String, String> b = this.again.getOrDefault(tick, Map.of());
            for (String key : union(a.keySet(), b.keySet())) {
                if (!String.valueOf(a.get(key)).equals(String.valueOf(b.get(key)))) {
                    random.add(key);
                }
            }
        }
        for (Integer tick : union(this.oracle.keySet(), this.bridge.keySet())) {
            Map<String, String> a = this.oracle.getOrDefault(tick, Map.of());
            Map<String, String> c = this.bridge.getOrDefault(tick, Map.of());
            for (String key : union(a.keySet(), c.keySet())) {
                if (random.contains(key) || tolerated(key) || DROPPED.matcher(key).find() || era(a.get(key), c.get(key))
                        || String.valueOf(a.get(key)).equals(String.valueOf(c.get(key)))) {
                    continue;
                }
                firstTick = firstTick < 0 ? tick : firstTick;
                if (differences.size() < 40) {
                    differences.add(tick + " " + key + ": original " + a.get(key) + ", bridge " + c.get(key));
                }
            }
        }
    }

    boolean matches() {
        return differences.isEmpty() && !oracle.isEmpty() && !bridge.isEmpty();
    }

    /**
     * Where a dropped item flies: both games throw a block's drop and a machine's spill with the world's random, which
     * they do not share; the item and its count are compared.
     */
    private static final Pattern DROPPED = Pattern.compile("^E Item#\\d+ (Pos|Motion|Rotation|Age|OnGround|FallDistance)");

    /**
     * A vanilla difference between the eras themselves, not the bridge's: 1.2.5's chest keeps its facing in its
     * metadata, Beta's keeps none, so a chest compares by its block alone. And a liquid's two blocks, flowing and
     * still, at the same level: a random block tick settles a flowing liquid that no longer spreads, and the games do
     * not share their random block ticks. Vanilla's water and lava name both blocks alike, so a mod's liquid that
     * names them {@code ...Moving} and {@code ...Still} compares as they do.
     */
    private static boolean era(String original, String bridge) {
        return original != null && bridge != null && (original.startsWith("tile.chest:") && bridge.startsWith(
                "tile.chest:") || still(original).equals(still(bridge)));
    }

    private static String still(String block) {
        return block.replaceFirst("^(tile\\.\\w+)Moving:", "$1Still:");
    }

    private boolean tolerated(String key) {
        for (Pattern pattern : tolerated) {
            if (pattern.matcher(key).find()) {
                return true;
            }
        }
        return false;
    }

    private static <T extends Comparable<T>> Set<T> union(Set<T> a, Set<T> b) {
        Set<T> out = new TreeSet<>(a);
        out.addAll(b);
        return out;
    }

    static Map<Integer, Map<String, String>> read(Path trace) throws IOException {
        Map<Integer, Map<String, String>> out = new TreeMap<>();
        if (trace == null || !Files.exists(trace)) {
            return out;
        }
        for (String line : Files.readAllLines(trace, StandardCharsets.UTF_8)) {
            int space = line.indexOf(' ');
            int eq = line.indexOf('=', space);
            if (space < 0 || eq < 0) {
                continue;
            }
            out.computeIfAbsent(Integer.parseInt(line.substring(0, space)), k -> new TreeMap<>())
                    .put(line.substring(space + 1, eq).trim(), line.substring(eq + 1));
        }
        return out;
    }
}
