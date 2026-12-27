package lazuli.loader.tool.worldkit.game;

import java.util.ArrayList;
import java.util.List;
import lazuli.loader.tool.worldkit.Node;

/**
 * One piece of scenery, collected before it is placed: block edits in local coordinates ({@code y = 0}
 * is the floor, {@code y = 1} the first block above it) around an origin, optionally mirrored along
 * x or z (stairs, signs, torches, ladders and pumpkins turn with the mirror). {@link #place} checks
 * every edit against the {@link Guard} and places all of them or none, so a piece never stands half
 * built; with {@code clip} the refused edits are dropped instead. Columns the piece covers are marked
 * used.
 */
final class Stamp {
    private static final int TEXT_NONE = 0;
    private static final int TEXT_LINES = 1;
    private final int ox;
    private final int oy;
    private final int oz;
    private final boolean mx;
    private final boolean mz;
    /** {@code x, y, z, id, meta, text kind}. */
    private final List<int[]> cells = new ArrayList<>();
    private final List<String[]> texts = new ArrayList<>();
    String refused;

    Stamp(int ox, int oy, int oz, boolean mx, boolean mz) {
        this.ox = ox;
        this.oy = oy;
        this.oz = oz;
        this.mx = mx;
        this.mz = mz;
    }

    int wx(int lx) {
        return ox + (mx ? -lx : lx);
    }

    int wz(int lz) {
        return oz + (mz ? -lz : lz);
    }

    void set(int lx, int ly, int lz, int id, int meta) {
        cells.add(new int[] {wx(lx), oy + ly, wz(lz), id, turn(id, meta), TEXT_NONE});
        texts.add(null);
    }

    void fill(int x0, int y0, int z0, int x1, int y1, int z1, int id, int meta) {
        for (int x = Math.min(x0, x1); x <= Math.max(x0, x1); x++) {
            for (int z = Math.min(z0, z1); z <= Math.max(z0, z1); z++) {
                for (int y = Math.min(y0, y1); y <= Math.max(y0, y1); y++) {
                    set(x, y, z, id, meta);
                }
            }
        }
    }

    /** A standing ({@code Site.SIGN}, rotation) or wall ({@code Site.WALL_SIGN}, facing) sign. */
    void sign(int lx, int ly, int lz, int id, int meta, String... lines) {
        cells.add(new int[] {wx(lx), oy + ly, wz(lz), id, turn(id, meta), TEXT_LINES});
        texts.add(lines);
    }

    /** Metadata of a vanilla block after this stamp's mirror. */
    private int turn(int id, int meta) {
        int m = meta;
        if (mx) {
            m = turnOne(id, m, true);
        }
        if (mz) {
            m = turnOne(id, m, false);
        }
        return m;
    }

    private static int turnOne(int id, int m, boolean alongX) {
        switch (id) {
            case 53:
            case 67:
                return alongX ? swap(m, 0, 1) : swap(m, 2, 3);
            case 65:
            case 68:
                return alongX ? swap(m, 4, 5) : swap(m, 2, 3);
            case 50:
            case 75:
            case 76:
                return alongX ? swap(m, 1, 2) : swap(m, 3, 4);
            case 63:
                return alongX ? (16 - m) & 15 : (8 - m) & 15;
            case 86:
            case 91:
                return alongX ? swap(m, 1, 3) : swap(m, 0, 2);
            default:
                return m;
        }
    }

    private static int swap(int m, int a, int b) {
        return m == a ? b : m == b ? a : m;
    }

    /**
     * Adds a list of ops ({@code ["fill", x0, y0, z0, x1, y1, z1, id, meta]}, {@code ["set", x, y, z, id,
     * meta]}, {@code ["sign" | "wall", x, y, z, rotation | facing, lines...]}, {@code ["district", x, y,
     * z, facing, index]}, {@code ["title", x, y, z, rotation]} (the lot's name; rotation -1 faces its
     * street), {@code ["ring", x, y, z, radius, id, meta]}, {@code ["tree", x, z, kind]}, {@code ["prefab",
     * name, x, y, z]}).
     */
    void ops(List<Node> ops, Scenery scenery, int dx, int dy, int dz) {
        for (Node op : ops) {
            List<Node> a = op.list(null);
            String name = a.get(0).text();
            switch (name) {
                case "fill":
                    fill(n(a, 1) + dx, n(a, 2) + dy, n(a, 3) + dz, n(a, 4) + dx, n(a, 5) + dy, n(a, 6) + dz, n(a, 7), n(a, 8));
                    break;
                case "set":
                    set(n(a, 1) + dx, n(a, 2) + dy, n(a, 3) + dz, n(a, 4), n(a, 5));
                    break;
                case "sign":
                case "wall":
                    String[] lines = new String[Math.max(0, a.size() - 5)];
                    for (int i = 0; i < lines.length; i++) {
                        lines[i] = a.get(5 + i).text();
                    }
                    sign(n(a, 1) + dx, n(a, 2) + dy, n(a, 3) + dz, name.equals("sign") ? Site.SIGN : Site.WALL_SIGN, n(a, 4), lines);
                    break;
                case "district":
                    sign(n(a, 1) + dx, n(a, 2) + dy, n(a, 3) + dz, Site.WALL_SIGN, n(a, 4), scenery.district(n(a, 5)));
                    break;
                case "title":
                    sign(n(a, 1) + dx, n(a, 2) + dy, n(a, 3) + dz, Site.SIGN, n(a, 4) < 0 ? scenery.facing : n(a, 4), scenery.title());
                    break;
                case "ring":
                    for (int x = -n(a, 4); x <= n(a, 4); x++) {
                        for (int z = -n(a, 4); z <= n(a, 4); z++) {
                            if (Math.round(Math.sqrt(x * x + z * z)) == n(a, 4)) {
                                set(n(a, 1) + dx + x, n(a, 2) + dy, n(a, 3) + dz + z, n(a, 5), n(a, 6));
                            }
                        }
                    }
                    break;
                case "tree":
                    Greens.tree(this, n(a, 1) + dx, n(a, 2) + dz, a.get(3).text(), wx(n(a, 1) + dx) * 31 + wz(n(a, 2) + dz));
                    break;
                case "prefab":
                    ops(scenery.prefab(a.get(1).text()), scenery, n(a, 2) + dx, n(a, 3) + dy, n(a, 4) + dz);
                    break;
                default:
                    throw new IllegalArgumentException("unknown scenery op " + name);
            }
        }
    }

    private static int n(List<Node> a, int i) {
        return i < a.size() ? ((Number) a.get(i).raw()).intValue() : 0;
    }

    /**
     * Places every edit, or none when one is refused ({@code clip}: the refused ones are dropped);
     * true when placed. An {@code exclusive} piece (a tree, a bed) also needs its columns unused by
     * earlier scenery.
     */
    boolean place(Site site, Guard guard, boolean clip, boolean exclusive) {
        List<Integer> keep = new ArrayList<>();
        for (int i = 0; i < cells.size(); i++) {
            int[] c = cells.get(i);
            String why = guard.refuse(c[0], c[1], c[2], c[3]);
            if (why == null && exclusive && guard.used(c[0], c[2])) {
                why = "taken by other scenery";
            }
            if (why != null && !clip) {
                refused = why + " at " + c[0] + " " + c[1] + " " + c[2];
                return false;
            }
            if (why == null) {
                keep.add(i);
            }
        }
        for (int i : keep) {
            int[] c = cells.get(i);
            if (c[5] == TEXT_LINES) {
                site.text(c[0], c[1], c[2], c[3], c[4], texts.get(i));
            } else if (site.world.getBlock(c[0], c[1], c[2]) != c[3] || site.world.getBlockMetadata(c[0], c[1], c[2]) != c[4]) {
                site.set(c[0], c[1], c[2], c[3], c[4], true, "scenery");
            }
        }
        for (int i : keep) {
            guard.use(cells.get(i)[0], cells.get(i)[2]);
        }
        return true;
    }
}
