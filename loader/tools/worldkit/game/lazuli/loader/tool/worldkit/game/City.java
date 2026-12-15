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
import lazuli.loader.tool.worldkit.Json;
import lazuli.loader.tool.worldkit.Node;
import net.minecraft.client.Minecraft;
import net.minecraft.util.math.Vec3i;

/**
 * Builds a layout file into the open world once: the flat base, the hub and its avenue, then each
 * district's lots in rows (a {@code museum} district gets one plot per archive, a {@code fixtures}
 * district the fixture files it lists, relative to the layout; each museum district with a
 * {@code board} title also gets that plot of signs for every archive without a plot that its
 * {@code skip} keeps, {@link Board}, after all districts are built), streets last so they cut through
 * nothing; a layout that names a {@code scenery} file is then dressed ({@link Scenery}). Writes
 * {@code lots.json} (the lot metadata) and {@code build.log} to the output directory
 * and a marker into the world's data folder; a world that has the marker is left alone.
 */
final class City {
    private City() {
    }

    /**
     * Loads the layout's square so its decoration runs before the build; false when the world
     * already holds a layout. The player moves to the centre first: a client world keeps only the
     * chunks within 15 of the player's chunk, so a layout's radius plus its two-chunk ring must stay
     * inside that window (radius 208 at most).
     */
    static boolean prepare(Minecraft mc, Path layoutFile, Consumer<String> say) throws IOException {
        File marker = mc.world.storage.getDataFile("worldkit-city");
        if (marker.exists()) {
            say.accept("this world already holds a layout (" + marker + "); not building");
            return false;
        }
        Node layout = Node.read(layoutFile);
        int[] c = layout.ints("center");
        int cx = c == null ? mc.world.getSpawnPoint().x : c[0];
        int cz = c == null ? mc.world.getSpawnPoint().z : c[1];
        Ground.load(new Site(mc), cx, cz, layout.num("radius", 160));
        mc.player.setPositionAndAngles(cx + 0.5, mc.world.getHeight(cx, cz) + 2.62, cz + 0.5, 0F, 0F);
        mc.player.fallDistance = 0;
        say.accept("chunks loaded; waiting for decoration");
        return true;
    }

    static void build(Minecraft mc, Catalog catalog, Path layoutFile, Path out, Consumer<String> say)
            throws IOException {
        File marker = mc.world.storage.getDataFile("worldkit-city");
        Node layout = Node.read(layoutFile);
        Site site = new Site(mc);
        Refs refs = new Refs(catalog);
        int[] c = layout.ints("center");
        int cx = c == null ? mc.world.getSpawnPoint().x : c[0];
        int cz = c == null ? mc.world.getSpawnPoint().z : c[1];
        int floor = layout.num("floor", 63);
        int radius = layout.num("radius", 160);
        int avenue = layout.num("avenue", 2);
        long start = System.currentTimeMillis();
        Ground.flatten(site, cx, cz, radius, floor, layout.num("clear_to", 127), layout.num("floor_lights", 0));
        say.accept("base flattened in " + (System.currentTimeMillis() - start) + " ms");
        List<Lot> lots = new ArrayList<>();
        List<Map<String, Object>> districts = new ArrayList<>();
        List<int[]> streets = new ArrayList<>();
        List<String[]> hubSigns = new ArrayList<>();
        List<Plan> plans = new ArrayList<>();
        List<Integer> counts = new ArrayList<>();
        Map<String, String> titles = titles(layout, layoutFile);
        List<String> plotted = new ArrayList<>();
        List<String> emptied = new ArrayList<>();
        List<Integer> boards = new ArrayList<>();
        List<Integer> firsts = new ArrayList<>();
        for (Node d : layout.list("districts")) {
            firsts.add(lots.size());
            int[] x = d.ints("x");
            Plan plan = new Plan(cx, cz, floor, x[0], x[1], d.num("start", 12), d.num("dir", 1), avenue);
            int before = lots.size();
            if (d.str("kind", "").equals("museum")) {
                Museum museum = new Museum(site, catalog, refs, d);
                for (String mod : museum.mods()) {
                    String title = titles.getOrDefault(mod, mod);
                    Lot lot = new Lot("museum/" + title, "museum", mod, d.num("plot_width", 34), 4);
                    lot.title = title;
                    int[] mark = plan.mark();
                    plan.place(lot);
                    if (museum.build(lot)) {
                        plan.grow(lot);
                        lots.add(lot);
                        plotted.add(mod);
                    } else {
                        museum.wipe(lot);
                        plan.rewind(mark);
                        emptied.add(mod);
                        say.accept("museum " + title + " shows nothing; it goes on the board");
                    }
                }
                if (d.has("board")) {
                    boards.add(plans.size());
                }
            } else {
                Fixtures fixtures = new Fixtures(site, refs);
                for (Node f : d.list("fixtures")) {
                    Node fixture = Node.read(layoutFile.resolveSibling(f.text()));
                    Lot lot = Fixtures.lot(fixture, d.str("name", "fixtures").toLowerCase());
                    lot.title = lot.name;
                    plan.place(lot);
                    fixtures.build(lot, fixture);
                    lots.add(lot);
                }
            }
            plans.add(plan);
            counts.add(lots.size() - before);
        }
        List<Lot> built = new ArrayList<>(lots);
        for (int board : boards) {
            Node d = layout.list("districts").get(board);
            List<String> skip = new ArrayList<>();
            for (Node n : d.list("skip")) {
                skip.add(n.text());
            }
            Lot lot = new Lot("museum/" + d.str("board", "Patches and tweaks"), "museum", "board", d.num("plot_width", 34), 4);
            lot.title = d.str("board", "Patches and tweaks");
            plans.get(board).place(lot);
            // with one board, it names every plot's stand-ins; with several, each its own district's
            List<Lot> from = boards.size() == 1 ? built : built.subList(firsts.get(board), firsts.get(board) + counts.get(board));
            List<String[]> standIns = new ArrayList<>();
            for (Lot l : from) {
                for (String key : l.standIns) {
                    standIns.add(new String[] {key, l.title});
                }
            }
            Board.build(site, lot, Board.archives(catalog.attribution, plotted, skip), catalog.attribution.replaced(), titles,
                    emptied, standIns);
            Museum.fence(site, lot);
            plans.get(board).grow(lot);
            lots.add(lot);
            counts.set(board, counts.get(board) + 1);
            say.accept("board: " + lot.facts.get("board_signs") + " archives with nothing to place"
                    + (boards.size() == 1 ? "" : " (" + lot.title + ")"));
        }
        for (int i = 0; i < plans.size(); i++) {
            Node d = layout.list("districts").get(i);
            Plan plan = plans.get(i);
            streets.addAll(plan.streets);
            Map<String, Object> dm = new LinkedHashMap<>();
            dm.put("name", d.str("name", "?"));
            dm.put("kind", d.str("kind", "fixtures"));
            dm.put("lots", counts.get(i));
            dm.put("reach", plan.reach(cz));
            districts.add(dm);
            if (plan.reach(cz) > radius) {
                site.failures.add("district " + d.str("name", "?") + " reaches " + plan.reach(cz) + ", past the radius "
                        + radius);
            }
            hubSigns.add(new String[] {d.str("name", "?"), d.str("where", ""), counts.get(i) + " lots"});
            say.accept("district " + d.str("name", "?") + ": " + counts.get(i) + " lots, reach " + plan.reach(cz));
        }
        for (int[] s : streets) {
            Ground.road(site, s[0], s[2], s[1], s[3], floor);
        }
        Ground.road(site, cx - avenue, cz - radius + 2, cx + avenue, cz + radius - 2, floor);
        Ground.road(site, cx - radius + 2, cz - avenue, cx + radius - 2, cz + avenue, floor);
        Ground.hub(site, cx, cz, floor, layout.num("hub", 15), hubSigns.toArray(new String[0][]));
        Ground.relight(site, cx, cz, radius);
        mc.world.setSpawnPoint(new Vec3i(cx, floor + 1, cz));
        mc.player.setPositionAndAngles(cx + 0.5, floor + 2.62, cz + 3.5, 180F, 0F);
        mc.player.fallDistance = 0;
        if (mc.player.health <= 0) {
            say.accept("the world's player died while the layout was built (health " + mc.player.health + ")");
        }
        Files.createDirectories(out);
        Map<String, Object> meta = Lots.document(layout, lots, districts, new int[] {cx, floor + 1, cz}, avenue);
        Files.write(out.resolve("lots.json"), Lots.pretty(meta).getBytes(StandardCharsets.UTF_8));
        if (layout.has("scenery")) {
            Scenery.apply(site, layout, Node.read(out.resolve("lots.json")), layoutFile.resolveSibling(layout.str("scenery", "")),
                    out, say);
        }
        List<String> log = new ArrayList<>(site.failures);
        Files.write(out.resolve("build.log"), log, StandardCharsets.UTF_8);
        Files.createDirectories(marker.toPath().getParent());
        Files.write(marker.toPath(), Json.write(meta.get("summary")).getBytes(StandardCharsets.UTF_8));
        say.accept("built " + lots.size() + " lots in " + (System.currentTimeMillis() - start) + " ms, "
                + site.failures.size() + " failed edits; metadata in " + out);
    }

    /** Display names for archives ({@code names}: a tab-separated file, archive then name, beside the layout). */
    private static Map<String, String> titles(Node layout, Path layoutFile) throws IOException {
        Map<String, String> out = new LinkedHashMap<>();
        if (layout.has("names")) {
            for (String line : Files.readAllLines(layoutFile.resolveSibling(layout.str("names", "")), StandardCharsets.UTF_8)) {
                String[] p = line.split("\t");
                if (p.length >= 2) {
                    out.put(p[0], p[1].replace('/', '-'));
                }
            }
        }
        return out;
    }
}
