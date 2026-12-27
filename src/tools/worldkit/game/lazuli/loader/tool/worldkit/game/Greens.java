package lazuli.loader.tool.worldkit.game;

/**
 * Vanilla greenery shapes, drawn into a {@link Stamp} in its local coordinates and varied by a seed so
 * the same layout always grows the same city: trees (oak, birch, spruce, a low bush), ponds with a sand
 * rim and reeds, and flower beds. Leaves are placed without their decay flag, so a tree or hedge with
 * no log in reach stays as it is.
 */
final class Greens {
    static final int LOG = 17;
    static final int LEAVES = 18;
    static final int WATER = 9;
    static final int SAND = 12;
    static final int CLAY = 82;
    static final int REED = 83;
    static final int TALL_GRASS = 31;
    static final int DANDELION = 37;
    static final int ROSE = 38;
    static final int SLAB = 44;

    private Greens() {
    }

    /** A well-mixed hash of two coordinates and a seed, never negative. */
    static int hash(int x, int z, int seed) {
        int h = x * 0x27d4eb2d ^ z * 0x165667b1 ^ seed * 0x9e3779b9;
        h ^= h >>> 15;
        h *= 0x85ebca6b;
        h ^= h >>> 13;
        return h & 0x7fffffff;
    }

    /** A tree of {@code kind} standing on the floor at local {@code (x, z)}. */
    static void tree(Stamp s, int x, int z, String kind, int seed) {
        int h = hash(x, z, seed);
        switch (kind) {
            case "birch":
                round(s, x, z, 5 + h % 2, 2, h);
                break;
            case "spruce":
                spruce(s, x, z, 6 + h % 3, h);
                break;
            case "bush":
                s.set(x, 1, z, LOG, 0);
                ball(s, x, 1, z, 1, 0, h);
                s.set(x, 2, z, LEAVES, 0);
                break;
            default:
                round(s, x, z, 4 + h % 2, 0, h);
                break;
        }
    }

    /** An oak or birch: a trunk and a rounded crown two wide, one wide on top. */
    private static void round(Stamp s, int x, int z, int height, int type, int h) {
        for (int y = height - 2; y <= height + 1; y++) {
            int r = y <= height - 1 ? 2 : 1;
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    boolean corner = Math.abs(dx) == r && Math.abs(dz) == r;
                    if (corner && (r == 1 && y == height + 1 || (h >> (y * 4 + (dx + 2) + (dz + 2)) & 1) == 0)) {
                        continue;
                    }
                    if (dx != 0 || dz != 0 || y > height) {
                        s.set(x + dx, y, z + dz, LEAVES, type);
                    }
                }
            }
        }
        for (int y = 1; y <= height; y++) {
            s.set(x, y, z, LOG, type);
        }
    }

    /** A spruce: a trunk and a cone of alternating rings, a single leaf on top. */
    private static void spruce(Stamp s, int x, int z, int height, int h) {
        s.set(x, height + 1, z, LEAVES, 1);
        int ring = 0;
        for (int y = height; y >= 3; y--) {
            int r = ring % 2 == 0 ? 1 : Math.min(2, 1 + (height - y) / 3);
            ball(s, x, y, z, r, 1, h + y);
            ring++;
        }
        for (int y = 1; y <= height; y++) {
            s.set(x, y, z, LOG, 1);
        }
    }

    private static void ball(Stamp s, int x, int y, int z, int r, int type, int h) {
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                if ((dx != 0 || dz != 0) && !(r > 1 && Math.abs(dx) == r && Math.abs(dz) == r)
                        && !(r == 1 && Math.abs(dx) + Math.abs(dz) == 2 && (h >> (dx + 1) * 3 + dz + 1 & 1) == 0)) {
                    s.set(x + dx, y, z + dz, LEAVES, type);
                }
            }
        }
    }

    /**
     * A pond {@code w} by {@code d} with its corner at local {@code (x, z)}: an oval of water two deep on
     * sand and clay, a sand rim one block wide around it, and reeds at two points of the rim.
     */
    static void pond(Stamp s, int x, int z, int w, int d, int seed) {
        double rx = w / 2.0;
        double rz = d / 2.0;
        for (int i = -1; i <= w; i++) {
            for (int k = -1; k <= d; k++) {
                double f = sq((i + 0.5 - rx) / rx) + sq((k + 0.5 - rz) / rz);
                double rim = sq((i + 0.5 - rx) / (rx + 1)) + sq((k + 0.5 - rz) / (rz + 1));
                if (f <= 1.0) {
                    boolean deep = f < 0.5;
                    s.set(x + i, 0, z + k, WATER, 0);
                    s.set(x + i, -1, z + k, deep ? WATER : SAND, 0);
                    if (deep) {
                        s.set(x + i, -2, z + k, (hash(i, k, seed) & 3) == 0 ? CLAY : SAND, 0);
                    }
                } else if (rim <= 1.0) {
                    s.set(x + i, 0, z + k, SAND, 0);
                    if (hash(i, k, seed) % 7 == 0) {
                        s.set(x + i, 1, z + k, REED, 0);
                        s.set(x + i, 2, z + k, REED, 0);
                    }
                }
            }
        }
    }

    private static double sq(double v) {
        return v * v;
    }

    /**
     * A flower bed {@code w} by {@code d} at local {@code (x, z)}: a stone slab rim around flowers and ferns,
     * with a floor light (glowstone under glass) at its centre, since the rim keeps out the light around.
     */
    static void bed(Stamp s, int x, int z, int w, int d, int seed) {
        for (int i = 0; i < w; i++) {
            for (int k = 0; k < d; k++) {
                boolean rim = i == 0 || k == 0 || i == w - 1 || k == d - 1;
                if (rim) {
                    s.set(x + i, 1, z + k, SLAB, 0);
                } else if (i == w / 2 && k == d / 2) {
                    s.set(x + i, 0, z + k, 20, 0);
                    s.set(x + i, -1, z + k, 89, 0);
                } else {
                    s.set(x + i, 0, z + k, 2, 0);
                    int pick = hash(x + i, z + k, seed) % 5;
                    s.set(x + i, 1, z + k, pick < 2 ? ROSE : pick < 4 ? DANDELION : TALL_GRASS, pick < 4 ? 0 : 1);
                }
            }
        }
    }
}
