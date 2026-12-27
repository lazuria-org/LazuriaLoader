package lazuli.loader.tool.worldkit.game;

import java.util.List;
import lazuli.loader.tool.worldkit.Node;

/**
 * The open ground between lots: the layout's floor lights are taken up from it (only where scenery may
 * go: inside a lot and on a road they stay), then it gets paths (paved strips, lit from under glass at
 * their centre line), a border just inside the square (a low wall with a hedge on it and lit posts, open
 * where a road reaches it), rows of trees, beds and lamps along lines, and a scatter of the same over
 * areas, each piece only where it fits whole. Positions are relative to the layout's centre.
 */
final class Landscape {
    private final Scenery scenery;
    private final Guard guard;
    private final Site site;

    Landscape(Scenery scenery) {
        this.scenery = scenery;
        this.guard = scenery.guard;
        this.site = scenery.site;
    }

    void takeUpFloorLights() {
        int f = guard.floor;
        for (int x = guard.cx - guard.radius; x <= guard.cx + guard.radius; x++) {
            for (int z = guard.cz - guard.radius; z <= guard.cz + guard.radius; z++) {
                if (site.world.getBlock(x, f, z) == Site.GLOWSTONE && site.world.getBlock(x, f + 1, z) == Site.AIR
                        && guard.refuse(x, f, z, Site.GRASS) == null) {
                    scenery.count("floor lights taken up", site.set(x, f, z, Site.GRASS, 0, true, "floor light"));
                }
            }
        }
    }

    void grow() {
        for (Node p : scenery.data.list("paths")) {
            path(p);
        }
        if (scenery.data.has("border")) {
            border(scenery.data.get("border"));
        }
        for (Node r : scenery.data.list("rows")) {
            row(r);
        }
        for (Node a : scenery.data.list("scatter")) {
            scatter(a);
        }
    }

    /**
     * A straight paved strip: {@code from}, {@code to}, {@code width}, {@code block}; optional {@code edge}
     * lines with a floor light every {@code edge_light_every}, a {@code centre} line ({@code dash}: that
     * many on, that many off) with a floor light every {@code light_every}.
     */
    private void path(Node p) {
        int[] a = p.ints("from");
        int[] b = p.ints("to");
        int[] block = p.ints("block");
        int[] centre = p.has("centre") ? p.ints("centre") : block;
        int[] edge = p.has("edge") ? p.ints("edge") : block;
        int half = p.num("width", 3) / 2;
        int every = p.num("light_every", 0);
        int edgeEvery = p.num("edge_light_every", 0);
        int dash = p.num("dash", 0);
        boolean alongX = Math.abs(b[0] - a[0]) >= Math.abs(b[1] - a[1]);
        Stamp s = new Stamp(guard.cx, guard.floor, guard.cz, false, false);
        int len = alongX ? b[0] - a[0] : b[1] - a[1];
        for (int t = 0; t <= Math.abs(len); t++) {
            int along = (alongX ? a[0] : a[1]) + Integer.signum(len) * t;
            for (int w = -half; w <= half; w++) {
                int x = alongX ? along : a[0] + w;
                int z = alongX ? a[1] + w : along;
                boolean rim = Math.abs(w) == half && half > 0;
                if (rim && edgeEvery > 0 && t % edgeEvery == 0 || w == 0 && every > 0 && t % every == every / 2) {
                    s.set(x, 0, z, Site.GLASS, 0);
                    s.set(x, -1, z, Site.GLOWSTONE, 0);
                    continue;
                }
                int[] use = rim ? edge : w == 0 && (dash == 0 || t / dash % 2 == 0) ? centre : block;
                s.set(x, 0, z, use[0], use[1]);
            }
        }
        scenery.count("paths", s.place(site, guard, true, false));
    }

    /** The edge of the square, {@code inset} blocks in: {@code layers} from the floor up, posts, open at roads. */
    private void border(Node b) {
        int ring = guard.radius - b.num("inset", 1);
        List<Node> layers = b.list("layers");
        List<Node> post = scenery.prefab(b.str("post", "border-post"));
        List<Node> gate = scenery.prefab(b.str("gate", "border-gate"));
        int every = b.num("post_every", 12);
        for (int t = -ring; t <= ring; t++) {
            int[][] cells = {{t, -ring, 1, 0}, {t, ring, 1, 0}, {-ring, t, 0, 1}, {ring, t, 0, 1}};
            for (int k = 0; k < 4; k++) {
                int[] c = cells[k];
                if (k >= 2 && Math.abs(t) == ring) {
                    continue;
                }
                int x = guard.cx + c[0];
                int z = guard.cz + c[1];
                int sx = Integer.signum(c[0]) * c[3];
                int sz = Integer.signum(c[1]) * c[2];
                if (road(x - sx, z - sz, sx, sz, 0, 0)) {
                    continue;
                }
                boolean beside = road(x - sx, z - sz, sx, sz, c[2], c[3]) || road(x - sx, z - sz, sx, sz, -c[2], -c[3]);
                Stamp s = new Stamp(x, guard.floor, z, false, false);
                if (beside) {
                    s.ops(gate, scenery, 0, 0, 0);
                } else if (Math.floorMod(t, every) == 0) {
                    s.ops(post, scenery, 0, 0, 0);
                } else {
                    for (int y = 0; y < layers.size(); y++) {
                        int[] l = layers.get(y).ints(null);
                        s.set(0, y + 1, 0, l[0], l[1]);
                    }
                }
                scenery.count(beside ? "border gates" : "border", s.place(site, guard, true, false));
            }
        }
    }

    /** A road one or two cells inward from {@code (x, z)}, moved {@code (ax, az)} along the ring: one ends there. */
    private boolean road(int x, int z, int sx, int sz, int ax, int az) {
        return guard.isRoad(x + ax, z + az) || guard.isRoad(x + ax - sx, z + az - sz);
    }

    /** Pieces at every {@code every} blocks from {@code from} to {@code to}, {@code items} in turn, mirrored copies. */
    private void row(Node r) {
        int[] a = r.ints("from");
        int[] b = r.ints("to");
        List<Node> items = r.list("items");
        int every = r.num("every", 8);
        int len = Math.max(Math.abs(b[0] - a[0]), Math.abs(b[1] - a[1]));
        List<Node> mirrors = r.list("mirror");
        for (int m = 0; m < Math.max(1, mirrors.size()); m++) {
            String mirror = mirrors.isEmpty() ? "" : mirrors.get(m).text();
            for (int t = 0, k = 0; t <= len; t += every, k++) {
                int x = a[0] + (b[0] - a[0]) * t / Math.max(1, len);
                int z = a[1] + (b[1] - a[1]) * t / Math.max(1, len);
                item(items.get(k % items.size()).text(), x, z, mirror, "rows");
            }
        }
    }

    /** Pieces on a jittered grid over {@code area}, chosen by weight from {@code items} ({@code none} leaves a gap). */
    private void scatter(Node a) {
        int[] area = a.ints("area");
        int step = a.num("step", 9);
        int jitter = a.num("jitter", 2);
        int seed = a.num("seed", 1);
        Node items = a.get("items");
        int total = 0;
        for (String k : items.keys()) {
            total += items.num(k, 0);
        }
        for (int x = area[0]; x <= area[2]; x += step) {
            for (int z = area[1]; z <= area[3]; z += step) {
                int h = Greens.hash(x, z, seed);
                int px = x + h % (2 * jitter + 1) - jitter;
                int pz = z + (h >> 8) % (2 * jitter + 1) - jitter;
                int pick = (h >> 16) % Math.max(1, total);
                for (String k : items.keys()) {
                    pick -= items.num(k, 0);
                    if (pick < 0) {
                        if (!k.equals("none")) {
                            item(k, px, pz, "", "scatter");
                        }
                        break;
                    }
                }
            }
        }
    }

    /** One piece by name: {@code tree:KIND}, {@code bed:WxD}, {@code pond:WxD} or {@code prefab:NAME}, centred on {@code (x, z)}. */
    private void item(String name, int x, int z, String mirror, String what) {
        Stamp s = new Stamp(guard.cx, guard.floor, guard.cz, mirror.contains("x"), mirror.contains("z"));
        String[] p = name.split(":", 2);
        String[] size = p.length > 1 ? p[1].split("x") : new String[0];
        int seed = Greens.hash(s.wx(x), s.wz(z), 7);
        switch (p[0]) {
            case "tree":
                Greens.tree(s, x, z, p[1], seed);
                break;
            case "bed":
                Greens.bed(s, x - Integer.parseInt(size[0]) / 2, z - Integer.parseInt(size[1]) / 2, Integer.parseInt(size[0]),
                        Integer.parseInt(size[1]), seed);
                break;
            case "pond":
                Greens.pond(s, x - Integer.parseInt(size[0]) / 2, z - Integer.parseInt(size[1]) / 2, Integer.parseInt(size[0]),
                        Integer.parseInt(size[1]), seed);
                break;
            default:
                s.ops(scenery.prefab(p[1]), scenery, x, 0, z);
                break;
        }
        scenery.count(what + " " + p[0], s.place(site, guard, false, true));
    }
}
