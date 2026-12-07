package lazuli.loader.tool.worldkit.game;

import java.util.List;
import lazuli.loader.tool.worldkit.Node;

/**
 * Scenery drawn from the lots and roads themselves, so it follows any layout: lamps along every road,
 * a hedge frame with lit posts around each plot of a kind (in the gap beside it and the row behind it,
 * a name post at its front corner), and an open-sided hall over each lot of a kind: pillars in the
 * gaps, a glass roof with plank beams above what is observed there (the lot is opened from two blocks
 * above its box), a chimney, a striped yard and a catwalk behind. Positions are in a lot's own frame:
 * {@code v} counts rows away from its street, {@code v = 0} the street's outer row (part of the lot),
 * {@code v = 1} the first row off the road.
 */
final class Frames {
    private final Scenery scenery;
    private final Guard guard;

    Frames(Scenery scenery) {
        this.scenery = scenery;
        this.guard = scenery.guard;
    }

    /** A lamp prefab beside each road every {@code every} blocks, sides alternating. */
    void roadLamps(Node spec) {
        int every = spec.num("every", 12);
        List<Node> lamp = scenery.prefab(spec.str("prefab", "lamp"));
        int off = spec.num("offset", 1);
        for (int[] r : guard.roads) {
            boolean alongX = r[2] - r[0] >= r[3] - r[1];
            int from = alongX ? r[0] : r[1];
            int to = alongX ? r[2] : r[3];
            int step = 0;
            for (int t = from + every / 2; t <= to; t += every) {
                int side = step++ % 2 == 0 ? (alongX ? r[1] - off : r[0] - off) : (alongX ? r[3] + off : r[2] + off);
                int x = alongX ? t : side;
                int z = alongX ? side : t;
                scenery.count("road lamps", stamp(lamp, x, z, false, true));
            }
        }
    }

    private boolean stamp(List<Node> ops, int x, int z, boolean clip, boolean exclusive) {
        Stamp s = new Stamp(x, guard.floor, z, false, false);
        s.ops(ops, scenery, 0, 0, 0);
        return s.place(scenery.site, guard, clip, exclusive);
    }

    /** One lot's frame: its box, its street side and the direction away from the street. */
    private static final class Frame {
        final int[] box;
        final int dir;
        final int edge;
        final int depth;

        Frame(int[] box, int dir) {
            this.box = box;
            this.dir = dir;
            this.edge = dir > 0 ? box[2] : box[5];
            this.depth = box[5] - box[2];
        }

        int z(int v) {
            return edge + dir * v;
        }
    }

    /** Hedge frames, lit posts and a name post for every lot of {@code kind}. */
    void plots(Node spec) {
        List<Node> hedge = scenery.prefab(spec.str("hedge", "hedge"));
        List<Node> post = scenery.prefab(spec.str("post", "hedge-post"));
        List<Node> gate = scenery.prefab(spec.str("gate", "gate-post"));
        int every = spec.num("post_every", 6);
        List<Node> lots = scenery.lots.list("lots");
        for (int i = 0; i < lots.size(); i++) {
            Node lot = lots.get(i);
            if (!lot.str("kind", "").equals(spec.str("kind", "museum"))) {
                continue;
            }
            Frame f = new Frame(guard.boxes.get(i), lot.num("dir", 1));
            scenery.title = lot.str("title", lot.str("name", ""));
            scenery.facing = f.dir > 0 ? 8 : 0;
            int left = f.box[0] - 1;
            int right = f.box[3] + 1;
            for (int v = 1; v <= f.depth + 1; v++) {
                boolean isPost = v % every == 0 || v == f.depth + 1;
                if (v == 1) {
                    scenery.count("plot gate posts", stamp(gate, right, f.z(v), false, false));
                } else {
                    stamp(isPost ? post : hedge, right, f.z(v), true, false);
                    stamp(isPost ? post : hedge, left, f.z(v), true, false);
                }
            }
            for (int x = left + 1; x < right; x++) {
                stamp((x - left) % every == 0 ? post : hedge, x, f.z(f.depth + 1), true, false);
            }
            scenery.count("plot frames", true);
        }
    }

    /** An open hall over every lot of {@code kind}. */
    void halls(Node spec) {
        List<Node> lots = scenery.lots.list("lots");
        int[] pillar = spec.ints("pillar");
        int[] glass = spec.ints("deck");
        int[] beam = spec.ints("beam");
        int[] edge = spec.ints("edge");
        int[] chimney = spec.ints("chimney");
        List<Node> stripes = spec.list("stripes");
        int catwalk = spec.num("catwalk", 6);
        for (int i = 0; i < lots.size(); i++) {
            Node lot = lots.get(i);
            if (!lot.str("kind", "").equals(spec.str("kind", "industrial"))) {
                continue;
            }
            int[] box = guard.boxes.get(i);
            Frame f = new Frame(box, lot.num("dir", 1));
            int roof = Math.max(spec.num("roof", 10), box[4] + 2 - guard.floor);
            guard.openAbove(box, guard.floor + roof);
            int l = box[0] - 1;
            int r = box[3] + 1;
            int back = f.depth + 1;
            Stamp s = new Stamp(0, guard.floor, 0, false, false);
            for (int v = 1; v <= back; v += v + 4 > back && v != back ? back - v : 4) {
                s.fill(l, 1, f.z(v), l, roof - 1, f.z(v), pillar[0], pillar[1]);
                s.fill(r, 1, f.z(v), r, roof - 1, f.z(v), pillar[0], pillar[1]);
            }
            for (int x = l; x <= r; x++) {
                for (int v = 0; v <= back; v++) {
                    boolean frame = x == l || x == r || v == 0 || v == back || (x - l) % 4 == 0;
                    s.set(x, roof, f.z(v), frame ? beam[0] : glass[0], frame ? beam[1] : glass[1]);
                }
                s.set(x, roof + 1, f.z(0), edge[0], edge[1]);
                s.set(x, roof + 1, f.z(back), edge[0], edge[1]);
                if (x != l && x != r) {
                    s.set(x, catwalk, f.z(back), 44, 2);
                }
                s.set(x, catwalk, f.z(back + 1), 85, 0);
                for (int v = back + 1; v <= back + 2 && !stripes.isEmpty(); v++) {
                    int[] w = stripes.get(Math.floorMod(x + v, 4) / 2 % stripes.size()).ints(null);
                    s.set(x, 0, f.z(v), w[0], w[1]);
                }
            }
            s.fill(r, 1, f.z(back + 2), r, spec.num("chimney_top", 16), f.z(back + 2), chimney[0], chimney[1]);
            s.set(r, spec.num("chimney_top", 16) + 1, f.z(back + 2), 44, 0);
            s.sign((l + r) / 2, roof, f.z(-1), Site.WALL_SIGN, f.dir > 0 ? 2 : 3, Scenery.lines(lot.str("title", "")));
            scenery.count("halls", s.place(scenery.site, guard, true, false));
        }
    }
}
