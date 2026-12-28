package lazuria.tests.accept;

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
 * {@code tolerate REGEX # why}: the regex finds the fact's key, or its trace line ({@code B 1,0,2 =tile.farmland:7})
 * in both games' traces, so a case can leave to chance only the value a random block tick sets (a farmland's
 * moisture, a crop's stage) and still compare the block. Every other fact must be equal, at the same tick.
 */
final class TraceCompare {
    /** A trace: tick, then {@code <what> <where> <path>} to its value. */
    private final Map<Integer, Map<String, String>> oracle;
    private final Map<Integer, Map<String, String>> again;
    private final Map<Integer, Map<String, String>> bridge;
    private final List<Pattern> tolerated = new ArrayList<>();
    final Set<String> random = new TreeSet<>();
    /** Every fact of the original's two runs, the random ones too. */
    private final Set<String> facts = new TreeSet<>();
    /** In a pack: the bridge's facts that only other mods of the pack write (see {@link #extra}). */
    final Set<String> extras = new TreeSet<>();
    final List<String> differences = new ArrayList<>();
    /** Each fact that differed, with its first difference, and at how many samples it did. */
    final Map<String, String> firsts = new TreeMap<>();
    final Map<String, Integer> samples = new TreeMap<>();
    int firstTick = -1;

    TraceCompare(Path oracle, Path again, Path bridge, Path caseFile) throws IOException {
        this(oracle, again, bridge, caseFile, false);
    }

    /** {@code pack}: the bridge played in a whole pack, whose other mods may add their own save data. */
    TraceCompare(Path oracle, Path again, Path bridge, Path caseFile, boolean pack) throws IOException {
        this.oracle = read(oracle);
        this.again = read(again);
        this.oracle.replaceAll((tick, sample) -> EntityPairs.drops(sample));
        this.again.replaceAll((tick, sample) -> EntityPairs.drops(sample));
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
                facts.add(key);
                if (!String.valueOf(a.get(key)).equals(String.valueOf(b.get(key)))) {
                    random.add(key);
                }
            }
        }
        Set<String> named = pack ? named(this.oracle) : Set.of();
        PackNames names = pack ? new PackNames(oracle.resolveSibling(oracle.getFileName() + ".ids"),
                bridge.resolveSibling(bridge.getFileName() + ".ids")) : null;
        for (Integer tick : union(this.oracle.keySet(), this.bridge.keySet())) {
            Map<String, String> a = this.oracle.getOrDefault(tick, Map.of());
            Map<String, String> c = new TreeMap<>();
            for (Map.Entry<String, String> fact : this.bridge.getOrDefault(tick, Map.of()).entrySet()) {
                c.put(names == null ? fact.getKey() : PackNames.key(fact.getKey()),
                        names == null ? fact.getValue() : names.asOriginal(fact.getValue()));
            }
            c = EntityPairs.drops(c);
            for (String key : union(a.keySet(), c.keySet())) {
                if (random.contains(key) || tolerated(key, a.get(key), c.get(key)) || DROPPED.matcher(key).find() || era(a.get(key), c.get(key))
                        || origin(key, a.get(key), c.get(key))
                        || String.valueOf(a.get(key)).equals(String.valueOf(c.get(key)))) {
                    continue;
                }
                if (pack && a.get(key) == null && extra(key, named)) {
                    extras.add(key.replaceAll("/\\d+/", "/#/"));
                    continue;
                }
                firstTick = firstTick < 0 ? tick : firstTick;
                String difference = tick + " " + key + ": original " + a.get(key) + ", bridge " + c.get(key);
                firsts.putIfAbsent(key, difference);
                samples.merge(key, 1, Integer::sum);
                if (differences.size() < 40) {
                    differences.add(difference);
                }
            }
        }
    }

    /**
     * How much of the case the original leaves to chance, for the verdict's line, or nothing. What an entity does is told
     * apart: a drop flies another way each time, but blocks, machines and stacks that differ from run to run may be the
     * whole of the case (a click between two frames, after which a request pipe ordered in one of the two runs).
     */
    String chance() {
        long things = random.stream().filter(key -> !key.startsWith("E ")).count();
        return random.isEmpty() ? "" : " (" + random.size() + " of " + facts.size() + " facts random in the original, "
                + things + " of them blocks, machines or stacks)";
    }

    /**
     * Each {@code <what> <where> <name>} the original's trace holds, a save data path's every name: what the 1.2.5
     * mods write there.
     */
    private static Set<String> named(Map<Integer, Map<String, String>> trace) {
        Set<String> out = new TreeSet<>();
        for (Map<String, String> sample : trace.values()) {
            for (String key : sample.keySet()) {
                String[] f = key.split(" ", 3);
                if (f.length == 3) {
                    for (String name : f[2].split("/")) {
                        out.add(f[0] + " " + f[1] + " " + name);
                    }
                }
            }
        }
        return out;
    }

    /**
     * A fact the original lacks at a place of the block entity or entity data whose last name the original never
     * writes there: another mod of the pack's own data on a 1.2.5 block entity or stack (StationAPI's
     * {@code ManagedInventoryData} and {@code attachments}, a backpack mod's flag on each stack). The 1.2.5 mods'
     * own data still compares, and so does each block, item and screen.
     */
    private static boolean extra(String key, Set<String> named) {
        String[] f = key.split(" ", 3);
        if (f.length < 3 || !(f[0].equals("T") || f[0].startsWith("E") || f[0].equals("P") && f[2].startsWith("tag/"))) {
            return false;
        }
        String[] names = f[2].split("/");
        String last = names[names.length - 1];
        for (int i = names.length - 1; i > 0 && last.matches("\\d+"); i--) {
            last = names[i - 1];
        }
        return !named.contains(f[0] + " " + f[1] + " " + last);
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
    static boolean era(String original, String bridge) {
        return original != null && bridge != null && (original.startsWith("tile.chest:") && bridge.startsWith(
                "tile.chest:") || still(original).equals(still(bridge)));
    }

    /**
     * A place a block entity saves as 0 in the original and as the origin's own in the bridge: the trace writes a raw
     * 0 as a mod's "no place set" (0i), so where the original's origin stands at 0 on that axis its machine's own
     * place (Forestry's farm templates) reads 0i while the bridge's, elsewhere, reads ~0i. The same place.
     */
    private static boolean origin(String key, String original, String bridge) {
        String last = key.substring(key.lastIndexOf('/') + 1);
        int space = last.lastIndexOf(' ');
        return "0i".equals(original) && "~0i".equals(bridge)
                && PLACE.matcher(space < 0 ? last : last.substring(space + 1)).matches();
    }

    /** A key naming a place on an axis, as the trace's save data writer reads it ({@code Nbt.axis}). */
    private static final Pattern PLACE = Pattern.compile(
            "([xyz])(?:Min|Max|Coord)?|target([XYZ])|([XYZ])Position|(?:head)?Pos([XYZ])");

    private static String still(String block) {
        return block.replaceFirst("^(tile\\.\\w+)Moving:", "$1Still:");
    }

    private boolean tolerated(String key, String original, String bridge) {
        for (Pattern pattern : tolerated) {
            if (pattern.matcher(key).find() || pattern.matcher(key + " =" + original).find()
                    && pattern.matcher(key + " =" + bridge).find()) {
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
