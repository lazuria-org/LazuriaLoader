package lazuli.loader.accept;

import java.io.IOException;
import java.lang.reflect.Method;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.BiConsumer;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * The check of a case played on a host ({@link Bridge125Case}): the host's save at the end against the original's
 * last sample of the case, place by place over the case's box from its origin's level up (below it the host has
 * its own ground where the original has a stone pad): each block (by the original's name and metadata) and
 * the items each block entity holds (by name, counted together: a player puts later than the case's ticks, so where
 * a machine moves a stack may differ, not what it holds). The original's own last stretch must hold still, else
 * the case is too short to compare on a host, and that is the finding. The original's names are the numbers of its
 * trace's {@code .ids}, the same on the host (the original's configuration).
 */
final class Bridge125CaseCheck {
    /** Ticks the original's end must hold still: how much later than the case a host's save is taken, about. */
    static final int SETTLED = 400;
    private final Bridge125Case kase;
    private final AcceptInputs in;
    private final Path world;
    private final int[] origin;
    private final Map<String, String> names = new TreeMap<>();
    private final List<Pattern> tolerated = new ArrayList<>();

    Bridge125CaseCheck(Bridge125Case kase, AcceptInputs in, Path world, int[] origin) {
        this.kase = kase;
        this.in = in;
        this.world = world;
        this.origin = origin;
    }

    /** The newest original play of the case that wrote its numbers ({@code a.txt.ids}). */
    static Path originalRun(Bridge125Case kase) throws IOException {
        Path cases = Path.of(AcceptInputs.env("ORACLE125_HOME", System.getProperty("user.home") + "/.cache/oracle125"),
                "traces", kase.name());
        try (Stream<Path> runs = Files.list(cases)) {
            return runs.filter(r -> Files.exists(r.resolve("a.txt.ids"))).max((a, b) -> Long.compare(
                    a.resolve("a.txt").toFile().lastModified(), b.resolve("a.txt").toFile().lastModified()))
                    .orElseThrow(() -> new IllegalStateException("play the oracle case " + kase.name() + " first"));
        }
    }

    void check(BiConsumer<Boolean, String> expect) throws Exception {
        Path run = originalRun(kase);
        for (String line : Files.readAllLines(run.resolve("a.txt.ids"), StandardCharsets.UTF_8)) {
            int name = line.indexOf(' ', line.indexOf(' ') + 1);
            names.put(line.substring(0, name), line.substring(name + 1));
        }
        for (String line : Files.readAllLines(kase.file(), StandardCharsets.UTF_8)) {
            if (line.startsWith("tolerate ")) {
                String regex = line.substring(9);
                tolerated.add(Pattern.compile((regex.contains(" #") ? regex.substring(0, regex.indexOf(" #")) : regex)
                        .trim()));
            }
        }
        TreeMap<Integer, Map<String, String>> samples = (TreeMap<Integer, Map<String, String>>) TraceCompare.read(
                run.resolve("a.txt"));
        int last = samples.lastKey();
        Map<String, String> end = state(samples.get(last));
        Integer before = samples.floorKey(last - SETTLED); // a host plays later than the case by about as much
        if (before == null || !state(samples.get(before)).equals(end)) {
            expect.accept(false, "the original still changes in its last stretch (" + before + " to " + last
                    + "): the case is too short to compare on a host");
            return;
        }
        Map<String, String> host = host();
        System.out.println("bridge125 case: the original ends with " + end);
        System.out.println("bridge125 case: the host saved " + host);
        for (String key : new java.util.TreeSet<>(union(end, host))) {
            if (!String.valueOf(end.get(key)).equals(String.valueOf(host.get(key))) && !tolerated(key)
                    && !TraceCompare.era(end.get(key), host.get(key))) {
                expect.accept(false, key + ": the original " + end.get(key) + ", the host " + host.get(key));
            }
        }
    }

    private boolean tolerated(String key) {
        return tolerated.stream().anyMatch(p -> p.matcher(key).find());
    }

    private static java.util.Set<String> union(Map<String, String> a, Map<String, String> b) {
        java.util.Set<String> out = new java.util.TreeSet<>(a.keySet());
        out.addAll(b.keySet());
        return out;
    }

    /** A sample's blocks ({@code B x,y,z}) and each place's held items ({@code T x,y,z items}: name to count). */
    private static Map<String, String> state(Map<String, String> sample) {
        Map<String, String> out = new TreeMap<>();
        Map<String, Map<String, Integer>> held = new TreeMap<>();
        for (Map.Entry<String, String> fact : sample.entrySet()) {
            String key = fact.getKey();
            if (key.startsWith("B ") && !key.split(",")[1].startsWith("-")) {
                out.put(key, fact.getValue());
            } else if (key.startsWith("T ") && key.endsWith("/id") && sample.containsKey(stem(key) + "Count")) {
                String count = sample.get(stem(key) + "Count");
                String place = key.substring(0, key.indexOf(' ', 2));
                held.computeIfAbsent(place, k -> new TreeMap<>()).merge(fact.getValue().replace("\"", ""),
                        Integer.parseInt(count.replaceAll("\\D", "")), Integer::sum);
            }
        }
        held.forEach((place, items) -> out.put(place + " items", items.toString()));
        return out;
    }

    private static String stem(String key) {
        return key.substring(0, key.length() - 2);
    }

    /** The host's save over the case's box, in the same shape. */
    private Map<String, String> host() throws Exception {
        Map<String, String> out = new TreeMap<>();
        int[] box = kase.box();
        try (URLClassLoader kit = Bridge125Host.Spot.kit(in)) {
            Class<?> type = kit.loadClass("lazuli.loader.tool.worldkit.Region");
            Object region = type.getConstructor(Path.class).newInstance(world);
            Method block = type.getMethod("block", int.class, int.class, int.class);
            Method meta = type.getMethod("meta", int.class, int.class, int.class);
            Method tile = type.getMethod("tile", int.class, int.class, int.class);
            for (int dx = box[0]; dx <= box[3]; dx++) {
                for (int dy = Math.max(0, box[1]); dy <= box[4]; dy++) { // below 0: the host's own ground
                    for (int dz = box[2]; dz <= box[5]; dz++) {
                        int x = origin[0] + dx;
                        int y = origin[1] + dy;
                        int z = origin[2] + dz;
                        String where = dx + "," + dy + "," + dz;
                        int id = (Integer) block.invoke(region, x, y, z) | high(x, y, z) << 8;
                        if (id != 0) {
                            out.put("B " + where, names.getOrDefault("block " + id, "#" + id) + ":"
                                    + meta.invoke(region, x, y, z));
                        }
                        Map<String, Integer> held = new TreeMap<>();
                        stacks(tile.invoke(region, x, y, z), held);
                        if (!held.isEmpty()) {
                            out.put("T " + where + " items", held.toString());
                        }
                    }
                }
            }
        }
        return out;
    }

    private final Map<String, byte[]> sidecars = new java.util.HashMap<>();

    /**
     * A block id's high byte, which wide ids keep beside the region files ({@code lazuli-wide/c.<x>.<z>.dat}, one
     * byte per block of the chunk): 0 where the chunk has none.
     */
    private int high(int x, int y, int z) throws IOException {
        String chunk = (x >> 4) + "." + (z >> 4);
        if (!sidecars.containsKey(chunk)) {
            Path file = world.resolve("lazuli-wide/c." + chunk + ".dat");
            byte[] bytes = null;
            if (Files.exists(file)) {
                try (java.io.InputStream in = new java.util.zip.GZIPInputStream(Files.newInputStream(file))) {
                    bytes = in.readAllBytes();
                }
            }
            sidecars.put(chunk, bytes);
        }
        byte[] bytes = sidecars.get(chunk);
        return bytes == null || y < 0 || y > 127 ? 0 : bytes[(x & 15) << 11 | (z & 15) << 7 | y] & 0xff;
    }

    /** Each item stack in a saved compound, at any depth, counted by the original's name for it. */
    private void stacks(Object value, Map<String, Integer> held) {
        if (value instanceof Map<?, ?> compound) {
            if (compound.get("id") instanceof Number id && compound.get("Count") instanceof Number count
                    && compound.get("Damage") instanceof Number damage) {
                String key = "item " + id.intValue() + ":" + damage.intValue();
                held.merge(names.getOrDefault(key, "#" + id + ":" + damage), count.intValue(), Integer::sum);
                return;
            }
            compound.values().forEach(v -> stacks(v, held));
        } else if (value instanceof List<?> list) {
            list.forEach(v -> stacks(v, held));
        }
    }
}
