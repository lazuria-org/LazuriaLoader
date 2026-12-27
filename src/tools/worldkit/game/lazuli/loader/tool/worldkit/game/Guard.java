package lazuli.loader.tool.worldkit.game;

import java.util.ArrayList;
import java.util.List;
import lazuli.loader.tool.worldkit.Node;

/**
 * Where scenery may go. Built from the layout and the lots it produced: every lot's box (its bounds
 * and its fixture boundary, all heights) is closed, as is every road (the avenue, the cross road and
 * each district's streets, from the floor up to {@code roadClear} above it, so the paths bots and
 * scenes walk stay as they are). A lot may be opened above a height ({@link #openAbove}) for a roof
 * that stays clear of what is observed there. Scenery also keeps to the layout's square and to vanilla
 * blocks. Columns that scenery already stands in are marked {@link #use used}, so later pieces do not
 * overlap earlier ones.
 */
final class Guard {
    /** The highest vanilla Beta 1.7.3 block id (the trapdoor); scenery never places a mod's block. */
    static final int VANILLA_TOP = 96;
    private static final byte FREE = 0;
    private static final byte LOT = 1;
    private static final byte ROAD = 2;
    final int cx;
    final int cz;
    final int radius;
    final int floor;
    final int roadClear;
    private final int size;
    private final byte[] zone;
    private final int[] above;
    private final boolean[] used;
    /** Lot boxes {@code [x0, y0, z0, x1, y1, z1]} (bounds and boundary merged), in lot order. */
    final List<int[]> boxes = new ArrayList<>();
    /** Road rectangles {@code [x0, z0, x1, z1]}: the avenue, the cross road, then the streets. */
    final List<int[]> roads = new ArrayList<>();

    Guard(Node layout, Node lots, int roadClear) {
        int[] c = lots.ints("center");
        this.cx = c[0];
        this.cz = c[2];
        this.floor = lots.num("floor", 63);
        this.radius = layout.num("radius", 160);
        this.roadClear = roadClear;
        this.size = 2 * radius + 1;
        this.zone = new byte[size * size];
        this.above = new int[size * size];
        this.used = new boolean[size * size];
        java.util.Arrays.fill(above, Integer.MAX_VALUE);
        int avenue = layout.num("avenue", 2);
        mark(cx - avenue, cz - radius + 2, cx + avenue, cz + radius - 2, ROAD);
        mark(cx - radius + 2, cz - avenue, cx + radius - 2, cz + avenue, ROAD);
        List<Node> districts = layout.list("districts");
        List<Node> counts = lots.list("districts");
        List<Node> all = lots.list("lots");
        int at = 0;
        for (int d = 0; d < counts.size() && d < districts.size(); d++) {
            int[] span = districts.get(d).ints("x");
            int xa = Math.min(cx + span[0], cx);
            int xb = Math.max(cx + span[1], cx);
            int n = counts.get(d).num("lots", 0);
            for (Node lot : all.subList(at, Math.min(all.size(), at + n))) {
                int dir = lot.num("dir", 1);
                int s = lot.num("street_z", 0) - dir;
                mark(xa, Math.min(s, s + 2 * dir), xb, Math.max(s, s + 2 * dir), ROAD);
            }
            at += n;
        }
        for (Node lot : all) {
            int[] box = lot.ints("bounds").clone();
            int[] boundary = lot.get("facts").ints("boundary");
            if (boundary != null) {
                for (int i = 0; i < 3; i++) {
                    box[i] = Math.min(box[i], boundary[i]);
                    box[i + 3] = Math.max(box[i + 3], boundary[i + 3]);
                }
            }
            boxes.add(box);
            mark(box[0], box[2], box[3], box[5], LOT);
        }
    }

    private void mark(int x0, int z0, int x1, int z1, byte kind) {
        int[] rect = {x0, z0, x1, z1};
        if (kind == ROAD && roads.stream().noneMatch(r -> java.util.Arrays.equals(r, rect))) {
            roads.add(rect);
        }
        for (int x = Math.max(x0, cx - radius); x <= Math.min(x1, cx + radius); x++) {
            for (int z = Math.max(z0, cz - radius); z <= Math.min(z1, cz + radius); z++) {
                int i = index(x, z);
                if (zone[i] != LOT) {
                    zone[i] = kind;
                }
            }
        }
    }

    boolean inside(int x, int z) {
        return Math.abs(x - cx) <= radius && Math.abs(z - cz) <= radius;
    }

    private int index(int x, int z) {
        return (x - cx + radius) * size + (z - cz + radius);
    }

    /** Opens the columns of a lot box from world height {@code y} up, for a roof. */
    void openAbove(int[] box, int y) {
        for (int x = box[0]; x <= box[3]; x++) {
            for (int z = box[2]; z <= box[5]; z++) {
                if (inside(x, z)) {
                    above[index(x, z)] = y;
                }
            }
        }
    }

    /** Why scenery may not set block {@code id} at a spot, or null when it may. */
    String refuse(int x, int y, int z, int id) {
        if (id < 0 || id > VANILLA_TOP) {
            return "not a vanilla block: " + id;
        }
        if (!inside(x, z) || y < 1 || y > 127) {
            return "outside the square";
        }
        int i = index(x, z);
        if (zone[i] == LOT && y < above[i]) {
            return "inside a lot";
        }
        if (zone[i] == ROAD && y >= floor && y <= floor + roadClear) {
            return "on a road";
        }
        return null;
    }

    boolean isRoad(int x, int z) {
        return inside(x, z) && zone[index(x, z)] == ROAD;
    }

    boolean isLot(int x, int z) {
        return inside(x, z) && zone[index(x, z)] == LOT;
    }

    boolean used(int x, int z) {
        return inside(x, z) && used[index(x, z)];
    }

    void use(int x, int z) {
        if (inside(x, z)) {
            used[index(x, z)] = true;
        }
    }
}
