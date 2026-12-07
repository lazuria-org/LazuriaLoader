package lazuli.loader.tool.worldkit;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Proves that a pass over a built world (scenery, say) left everything tests use where it was:
 * {@code java -cp LOADER_JAR lazuli.loader.tool.worldkit.LayoutCheck LOTS BEFORE AFTER [SCENES]} compares
 * saves of the same layout and fails (exit 1) on any difference in a lot's box (its bounds and its
 * fixture boundary, plus every {@code observe} box of the lot scenes in {@code SCENES}): a block id or
 * metadata, or a block entity appearing, going or changing kind. It also compares each station's block,
 * the floor and the two cells above it along every station's walking path (hub, avenue, street, post),
 * and the cells of every scene's start pose. {@code BEFORE} may name several saves, comma-separated: a
 * cell passes when it matches any of them, so the untouched save and a control run of the pass cover
 * both phases of a clock the open world moved. Block entities whose saved state differs (a furnace that
 * burned on while the world was open) are counted apart, as ticked state, and fail only with
 * {@code --strict}. Prints one line per check and the first differences.
 */
public final class LayoutCheck {
    private final List<Region> befores = new ArrayList<>();
    private final Region after;
    private final java.util.Set<String> layout = new java.util.LinkedHashSet<>();
    private final java.util.Set<String> seen = new java.util.HashSet<>();
    private int ticked;
    private final java.util.Map<Object, Integer> tickedKinds = new java.util.TreeMap<>();
    private long cells;

    private LayoutCheck(String before, Region after) {
        for (String b : before.split(",")) {
            befores.add(new Region(Paths.get(b)));
        }
        this.after = after;
    }

    public static void main(String[] args) throws IOException {
        List<String> plain = new ArrayList<>();
        boolean strict = false;
        for (String a : args) {
            if (a.equals("--strict")) {
                strict = true;
            } else {
                plain.add(a);
            }
        }
        if (plain.size() < 3) {
            throw new IllegalArgumentException("usage: LayoutCheck LOTS BEFORE AFTER [SCENES] [--strict]");
        }
        Node doc = Node.read(Paths.get(plain.get(0)));
        LayoutCheck check = new LayoutCheck(plain.get(1), new Region(Paths.get(plain.get(2))));
        int floor = doc.num("floor", 63);
        int boxes = 0;
        for (Node lot : doc.list("lots")) {
            check.box(lot.str("name", "?"), lot.ints("bounds"));
            boxes++;
            int[] boundary = lot.get("facts").ints("boundary");
            if (boundary != null) {
                check.box(lot.str("name", "?") + " boundary", boundary);
                boxes++;
            }
        }
        int stations = 0;
        int pathCells = 0;
        for (Node lot : doc.list("lots")) {
            for (Node s : lot.list("stations")) {
                int[] p = s.ints("pos");
                check.cell("station " + lot.str("name", "?"), p[0], p[1], p[2]);
                stations++;
                List<Node> path = s.list("path");
                for (int i = 0; i + 1 < path.size(); i++) {
                    pathCells += check.walk(lot.str("name", "?"), path.get(i).ints(null), path.get(i + 1).ints(null), floor);
                }
            }
        }
        int scenes = 0;
        if (plain.size() > 3) {
            try (DirectoryStream<Path> dir = Files.newDirectoryStream(Paths.get(plain.get(3)), "*.twin")) {
                for (Path scene : dir) {
                    check.scene(scene);
                    scenes++;
                }
            }
        }
        System.out.println("layout check: " + boxes + " lot boxes, " + stations + " stations, " + pathCells + " path cells, "
                + scenes + " scenes; " + check.cells + " cells compared");
        System.out.println("layout differences: " + check.layout.size());
        System.out.println("block entities with ticked state: " + check.ticked + (check.ticked > 0 ? " " + check.tickedKinds : ""));
        check.layout.stream().limit(40).forEach(line -> System.out.println("  " + line));
        boolean fail = !check.layout.isEmpty() || strict && check.ticked > 0;
        System.out.println(fail ? "FAIL" : "PASS");
        System.exit(fail ? 1 : 0);
    }

    private void box(String what, int[] b) {
        if (!seen.add(java.util.Arrays.toString(b))) {
            return;
        }
        for (int x = b[0]; x <= b[3]; x++) {
            for (int z = b[2]; z <= b[5]; z++) {
                for (int y = b[1]; y <= b[4]; y++) {
                    cell(what, x, y, z);
                }
            }
        }
    }

    private void cell(String what, int x, int y, int z) {
        cells++;
        String first = null;
        for (Region before : befores) {
            String why = differs(before, x, y, z);
            if (why == null) {
                return;
            }
            first = first == null ? why : first;
        }
        if (first.isEmpty()) {
            ticked++;
            tickedKinds.merge(String.valueOf(id(befores.get(0).tile(x, y, z))), 1, Integer::sum);
        } else {
            layout.add(what + ": " + first + " at " + x + " " + y + " " + z);
        }
    }

    /** Null when the cell is the same in both saves, "" when only a block entity's state moved, else what changed. */
    private String differs(Region before, int x, int y, int z) {
        int ia = before.block(x, y, z);
        int ib = after.block(x, y, z);
        if (ia != ib || before.meta(x, y, z) != after.meta(x, y, z)) {
            return "block was " + ia + ":" + before.meta(x, y, z) + ", now " + ib + ":" + after.meta(x, y, z);
        }
        Object ta = before.tile(x, y, z);
        Object tb = after.tile(x, y, z);
        if ((ta == null) != (tb == null) || ta != null && !Objects.equals(id(ta), id(tb))) {
            return "block entity was " + id(ta) + ", now " + id(tb);
        }
        return ta != null && !ta.equals(tb) ? "" : null;
    }

    private static Object id(Object tile) {
        return tile instanceof java.util.Map ? ((java.util.Map<?, ?>) tile).get("id") : null;
    }

    /** The floor and two cells above it on a straight leg of a walking path; the number of columns. */
    private int walk(String what, int[] a, int[] b, int floor) {
        int n = Math.max(Math.abs(b[0] - a[0]), Math.abs(b[1] - a[1]));
        for (int t = 0; t <= n; t++) {
            int x = a[0] + Integer.signum(b[0] - a[0]) * Math.min(t, Math.abs(b[0] - a[0]));
            int z = a[1] + Integer.signum(b[1] - a[1]) * Math.min(t, Math.abs(b[1] - a[1]));
            for (int y = floor; y <= floor + 2; y++) {
                cell("path to " + what, x, y, z);
            }
        }
        return n + 1;
    }

    /** A scene's start pose: the cell under its feet, its feet and its head. */
    private void scene(Path scene) throws IOException {
        for (String line : Files.readAllLines(scene, StandardCharsets.UTF_8)) {
            String[] w = line.trim().split("\\s+");
            if (w.length >= 4 && w[0].equals("start")) {
                int x = (int) Math.floor(Double.parseDouble(w[1]));
                int y = (int) Math.floor(Double.parseDouble(w[2]));
                int z = (int) Math.floor(Double.parseDouble(w[3]));
                for (int dy = -1; dy <= 1; dy++) {
                    cell("start of " + scene.getFileName(), x, y + dy, z);
                }
            } else if (w.length >= 8 && w[0].equals("observe")) {
                int[] b = new int[6];
                for (int i = 0; i < 6; i++) {
                    b[i] = Integer.parseInt(w[2 + i]);
                }
                box("observed by " + scene.getFileName(), b);
            }
        }
    }
}
