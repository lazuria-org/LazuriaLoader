package lazuria.tests.accept;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;

/** The comparisons of a case a guest played on a host ({@link Guests125}). */
final class GuestViews {
    /** Ticks the host's world may be ahead of the original's: none in single player's tick order, one in its own. */
    private final int shift;
    private final Path caseFile;
    private final Path original;
    private final boolean pack;

    GuestViews(Path caseFile, Path original, boolean pack, int shift) {
        this.shift = shift;
        this.caseFile = caseFile;
        this.original = original;
        this.pack = pack;
    }

    /** The host's trace, of each tick, against the original's samples. */
    List<String> host(Path trace) throws IOException {
        TraceHistory host = new TraceHistory(trace);
        Map<Integer, Map<String, String>> truth = TraceCompare.read(original.resolve("a.txt"));
        Path near = trace.resolveSibling("host-near.txt");
        host.renamed("\"" + Guests125.GUEST + "\"", "\"Solo\""); // the original's player; a machine keeps its owner's name
        int[] shifted = nearest(host, truth, near, trace, (key, tick) -> new int[] {tick - shift, tick + shift});
        TraceCompare compare = new TraceCompare(original.resolve("a.txt"), original.resolve("b.txt"), near, caseFile, pack);
        System.out.println("guests125: host against the original at " + truth.size() + " samples: " + shifted[0]
                + " facts, " + shifted[1] + " of them within " + shift + " ticks and not at the tick, "
                + compare.random.size() + " left to the original's own chance");
        return named("host", compare, "the original", "the host");
    }

    /** What the guest's client showed against the host ({@link GuestCompare}). */
    List<String> guest(String what, Path trace, Path guestTrace) throws IOException {
        List<Pattern> tolerated = new ArrayList<>();
        for (String line : Files.readAllLines(caseFile, StandardCharsets.UTF_8)) {
            if (line.startsWith("tolerate ")) {
                tolerated.add(Pattern.compile(line.substring(9).replaceAll(" #.*", "").trim()));
            }
        }
        Map<Integer, Map<String, String>> seen = TraceCompare.read(guestTrace);
        GuestCompare compare = new GuestCompare(new TraceHistory(trace), seen, tolerated);
        System.out.println("guests125: " + what + ": the guest's view at " + seen.size() + " samples: " + compare.compared
                + " facts, " + compare.late + " of them the host's of up to " + GuestCompare.LAG + " ticks before"
                + (compare.lost.isEmpty() ? "" : "; a pipe's item out of the guest's sight at " + compare.lost));
        List<String> out = new ArrayList<>();
        compare.firsts.forEach((key, first) -> out.add(what + ": " + first + " (" + compare.samples.get(key) + " samples)"));
        if (seen.isEmpty() || compare.compared == 0) {
            out.add(what + ": nothing was compared");
        }
        return out;
    }

    /** The data the guest's stacks carry beside the host's ({@code guest/together/Tags}), where they differ. */
    List<String> tags(String what, Path tags) throws IOException {
        List<String> out = new ArrayList<>();
        int carried = 0;
        int differ = 0;
        for (String line : Files.readAllLines(tags, StandardCharsets.UTF_8)) {
            String[] f = line.split("\\|", -1);
            carried += f[1].isEmpty() ? 0 : f[1].split(" ").length;
            if (!f[1].equals(f[2])) {
                if (differ++ == 0) {
                    out.add(what + ": " + f[0] + " stack data: the host " + f[1] + ", the guest " + f[2]);
                }
            }
        }
        System.out.println("guests125: " + what + ": " + carried + " stacks with data of their own, differing at "
                + differ + " samples");
        return out;
    }

    /** The bars and gauges of the open screens ({@code guest/together/GaugeCheck}). */
    List<String> gauges(Path gauges) throws IOException {
        List<String> out = new ArrayList<>();
        int ok = 0;
        for (String line : Files.exists(gauges) ? Files.readAllLines(gauges, StandardCharsets.UTF_8) : List.<String>of()) {
            if (line.startsWith("FAIL ")) {
                out.add("screen: " + line.substring(5));
            } else {
                ok++;
            }
        }
        System.out.println("guests125: screen: " + (ok + out.size()) + " numbers behind open screens, " + out.size()
                + " wrong");
        return out;
    }

    /** Whether each machine works for the guest as for the host, at each tick ({@code guest/together/LooksCheck}). */
    List<String> looks(Path looks) throws IOException {
        List<String> out = new ArrayList<>();
        int went = 0;
        List<String> lines = Files.exists(looks) ? Files.readAllLines(looks, StandardCharsets.UTF_8) : List.of();
        for (String line : lines) {
            went += line.contains(" on 0 times") ? 0 : 1;
            if (line.startsWith("FAIL ")) {
                out.add("works: " + line.substring(5));
            }
        }
        System.out.println("guests125: works: " + lines.size() + " machines, " + went + " went on, " + out.size() + " wrong");
        return out;
    }

    /** What the guest held as it left against what it holds back in the world. */
    List<String> kept(String what, Path before, Path after) throws IOException {
        TraceHistory left = new TraceHistory(before);
        Map<String, String> then = left.all(left.last);
        Map<String, String> now = new TraceHistory(after).all(1);
        List<String> out = new ArrayList<>();
        TreeSet<String> keys = new TreeSet<>(then.keySet());
        keys.addAll(now.keySet());
        for (String key : keys) {
            if (key.startsWith("I ") && !String.valueOf(then.get(key)).equals(String.valueOf(now.get(key)))) {
                out.add(what + ": " + key + ": held " + then.get(key) + " as it left, " + now.get(key) + " back");
            }
        }
        return out;
    }

    private interface Window {
        int[] around(String key, int tick);
    }

    /**
     * The history as one trace at the ticks of {@code others}: each fact as the other side has it when the history had
     * it so within the window, else as it was at the tick. Answers how many facts, and how many only the window found.
     */
    private static int[] nearest(TraceHistory history, Map<Integer, Map<String, String>> others, Path out, Path ids,
            Window window) throws IOException {
        int[] count = new int[2];
        List<String> lines = new ArrayList<>();
        for (Map.Entry<Integer, Map<String, String>> other : others.entrySet()) {
            int tick = other.getKey();
            Map<String, String> here = history.all(tick);
            TreeMap<String, String> facts = new TreeMap<>(here);
            other.getValue().keySet().forEach(key -> facts.putIfAbsent(key, null));
            for (String key : facts.keySet()) {
                String theirs = other.getValue().get(key);
                String ours = here.get(key);
                int[] w = window.around(key, tick);
                count[0]++;
                if (!java.util.Objects.equals(ours, theirs) && history.had(key, theirs, w[0], w[1])) {
                    count[1]++;
                    ours = theirs;
                }
                if (ours != null) {
                    lines.add(tick + " " + key + " =" + ours);
                }
            }
        }
        Files.write(out, lines, StandardCharsets.UTF_8);
        Path names = ids.resolveSibling(ids.getFileName() + ".ids");
        if (Files.exists(names)) {
            Files.copy(names, out.resolveSibling(out.getFileName() + ".ids"), StandardCopyOption.REPLACE_EXISTING);
        }
        return count;
    }

    private static List<String> named(String what, TraceCompare compare, String first, String second) {
        List<String> out = new ArrayList<>();
        for (Map.Entry<String, String> fact : compare.firsts.entrySet()) {
            out.add(what + ": " + fact.getValue().replace(": original ", ": " + first + " ").replace(", bridge ", ", "
                    + second + " ") + " (" + compare.samples.get(fact.getKey()) + " samples)");
        }
        if (out.isEmpty() && !compare.matches()) {
            out.add(what + ": nothing was compared");
        }
        return out;
    }
}
