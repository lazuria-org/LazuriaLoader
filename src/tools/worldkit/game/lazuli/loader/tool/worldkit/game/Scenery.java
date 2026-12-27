package lazuli.loader.tool.worldkit.game;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import lazuli.loader.tool.worldkit.Node;
import net.minecraft.client.Minecraft;

/**
 * A scenery pass over a built layout, from a data file: vanilla blocks only, and only where the
 * {@link Guard} allows, so no lot, road or path the tests use changes. In order: the floor lights on
 * open ground are taken up, the file's placed pieces go down ({@code place}: named prefabs, trees,
 * ponds and beds at the hub or at a lot), then the frames drawn from the lots ({@link Frames}), the
 * landscape ({@link Landscape}), and last the night light ({@link Nightlight}), which lights every
 * open cell a hostile mob could spawn on and keeps each lot at least as safe as before. It runs at the
 * end of a layout build ({@code "scenery"} in the layout), or alone on a world that already holds a
 * layout ({@code worldkit.scenery}); a marker keeps it from running twice. Writes {@code scenery.log}.
 * A data file with {@code "edits": false} opens, passes and saves the world the same way without
 * changing it: a control to compare a dressed world against.
 */
final class Scenery {
    final Site site;
    final Guard guard;
    final Node layout;
    final Node lots;
    final Node data;
    private final Map<String, List<Node>> prefabs = new LinkedHashMap<>();
    private final Map<String, int[]> counts = new LinkedHashMap<>();
    final List<String> log = new ArrayList<>();
    String title = "";
    /** The standing-sign rotation that faces the street of the lot being dressed. */
    int facing;

    private Scenery(Site site, Node layout, Node lots, Path file) throws IOException {
        this.site = site;
        this.layout = layout;
        this.lots = lots;
        this.data = Node.read(file);
        this.guard = new Guard(layout, lots, data.num("road_clear", 4));
        for (Node name : data.list("prefabs")) {
            Node defs = Node.read(file.resolveSibling(name.text()));
            for (String key : defs.keys()) {
                prefabs.put(key, defs.list(key));
            }
        }
    }

    /** Moves the player to the layout's centre and loads its square; false when the world has no layout or is dressed. */
    static boolean prepare(Minecraft mc, Path file, Consumer<String> say) throws IOException {
        if (!mc.world.storage.getDataFile("worldkit-city").exists()) {
            say.accept("this world holds no layout; no scenery");
            return false;
        }
        if (mc.world.storage.getDataFile("worldkit-scenery").exists()) {
            say.accept("this world already has its scenery; not dressing it again");
            return false;
        }
        Node lots = Node.read(file.resolveSibling(Node.read(file).str("lots", "lots.json")));
        int[] c = lots.ints("center");
        Ground.load(new Site(mc), c[0], c[2], Node.read(file.resolveSibling(Node.read(file).str("layout", "city.json"))).num("radius", 160));
        mc.player.setPositionAndAngles(c[0] + 0.5, c[1] + 1.62, c[2] + 0.5, 0F, 0F);
        mc.player.fallDistance = 0;
        return true;
    }

    /** The pass alone, on an open world that holds the layout named by the data file. */
    static void dress(Minecraft mc, Path file, Path out, Consumer<String> say) throws IOException {
        Node d = Node.read(file);
        apply(new Site(mc), Node.read(file.resolveSibling(d.str("layout", "city.json"))),
                Node.read(file.resolveSibling(d.str("lots", "lots.json"))), file, out, say);
    }

    static void apply(Site site, Node layout, Node lots, Path file, Path out, Consumer<String> say) throws IOException {
        long start = System.currentTimeMillis();
        long tick = site.world.getTime();
        Scenery s = new Scenery(site, layout, lots, file);
        s.run(say);
        List<String> head = new ArrayList<>();
        head.add("world time " + tick + " .. " + site.world.getTime() + ", " + (System.currentTimeMillis() - start) + " ms");
        for (Map.Entry<String, int[]> e : s.counts.entrySet()) {
            head.add(e.getKey() + ": " + e.getValue()[0] + " placed, " + e.getValue()[1] + " refused");
        }
        s.log.addAll(0, head);
        Files.createDirectories(out);
        Files.write(out.resolve("scenery.log"), s.log, StandardCharsets.UTF_8);
        File marker = site.world.storage.getDataFile("worldkit-scenery");
        Files.createDirectories(marker.toPath().getParent());
        Files.write(marker.toPath(), ("scenery " + file.getFileName() + "\n").getBytes(StandardCharsets.UTF_8));
        say.accept("scenery done in " + (System.currentTimeMillis() - start) + " ms; " + out.resolve("scenery.log"));
    }

    private void run(Consumer<String> say) {
        if (!data.flag("edits", true)) {
            log.add("control run: no edits");
            return;
        }
        int up = data.get("light").num("up", 24);
        int min = data.get("light").num("min", 8);
        Lighting before = new Lighting(site, guard, up);
        Landscape land = new Landscape(this);
        land.takeUpFloorLights();
        for (Node p : data.list("place")) {
            place(p);
        }
        Frames frames = new Frames(this);
        if (data.has("halls")) {
            frames.halls(data.get("halls"));
        }
        if (data.has("plots")) {
            frames.plots(data.get("plots"));
        }
        if (data.has("road_lamps")) {
            frames.roadLamps(data.get("road_lamps"));
        }
        land.grow();
        say.accept("scenery placed; lighting the night");
        Ground.relight(site, guard.cx, guard.cz, guard.radius);
        new Nightlight(this, before, up, min).run();
        int rounds = 0;
        while (site.world.doLightUpdates() && rounds++ < 1_000_000) {
            continue;
        }
        log.add("light update rounds: " + rounds);
        log.addAll(site.failures);
    }

    /** One placed piece: {@code prefab}, {@code tree}, {@code pond} or {@code bed}, at the hub or a lot, mirrored copies. */
    void place(Node p) {
        int[] at = p.ints("at");
        int ox = guard.cx;
        int oz = guard.cz;
        if (p.has("lot")) {
            int i = 0;
            for (Node lot : lots.list("lots")) {
                if (lot.str("name", "").equals(p.str("lot", ""))) {
                    ox = guard.boxes.get(i)[0];
                    oz = guard.boxes.get(i)[2];
                    title = lot.str("title", "");
                    facing = lot.num("dir", 1) > 0 ? 8 : 0;
                }
                i++;
            }
        }
        List<Node> mirrors = p.list("mirror");
        for (int m = 0; m < Math.max(1, mirrors.size()); m++) {
            String mirror = mirrors.isEmpty() ? "" : mirrors.get(m).text();
            Stamp s = new Stamp(ox, guard.floor, oz, mirror.contains("x"), mirror.contains("z"));
            String what;
            if (p.has("prefab")) {
                what = p.str("prefab", "");
                s.ops(prefab(what), this, at[0], at[1], at[2]);
            } else if (p.has("tree")) {
                what = "tree";
                Greens.tree(s, at[0], at[2], p.str("tree", "oak"), s.wx(at[0]) * 31 + s.wz(at[2]));
            } else {
                what = p.has("pond") ? "pond" : "bed";
                int[] size = p.ints(what);
                if (what.equals("pond")) {
                    Greens.pond(s, at[0], at[2], size[0], size[1], s.wx(at[0]) + s.wz(at[2]));
                } else {
                    Greens.bed(s, at[0], at[2], size[0], size[1], s.wx(at[0]) + s.wz(at[2]));
                }
            }
            boolean placed = s.place(site, guard, p.flag("clip", false), p.flag("exclusive", false));
            count(what, placed);
            if (!placed) {
                log.add("refused " + what + " (" + mirror + ") at " + java.util.Arrays.toString(at) + ": " + s.refused);
            }
        }
    }

    List<Node> prefab(String name) {
        List<Node> ops = prefabs.get(name);
        if (ops == null) {
            throw new IllegalArgumentException("no scenery prefab " + name);
        }
        return ops;
    }

    /** Sign lines for district {@code i} of the layout: its name, where it lies, its lot count. */
    String[] district(int i) {
        List<Node> ds = lots.list("districts");
        if (i >= ds.size()) {
            return new String[0];
        }
        String where = i < layout.list("districts").size() ? layout.list("districts").get(i).str("where", "") : "";
        String[] name = lines(ds.get(i).str("name", "?"));
        return new String[] {name[0], name.length > 1 ? name[1] : "", where, ds.get(i).num("lots", 0) + " lots"};
    }

    String[] title() {
        return lines(title);
    }

    /** Text wrapped at spaces into sign lines of at most 15 characters (four at most). */
    static String[] lines(String text) {
        List<String> out = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : text.split("\\s+")) {
            if (line.length() > 0 && line.length() + 1 + word.length() > 15) {
                out.add(line.toString());
                line.setLength(0);
            }
            line.append(line.length() > 0 ? " " : "").append(word);
        }
        out.add(line.toString());
        return out.subList(0, Math.min(4, out.size())).toArray(new String[0]);
    }

    void count(String what, boolean placed) {
        counts.computeIfAbsent(what, k -> new int[2])[placed ? 0 : 1]++;
    }
}
