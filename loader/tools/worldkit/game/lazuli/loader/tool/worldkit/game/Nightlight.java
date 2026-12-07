package lazuli.loader.tool.worldkit.game;

/**
 * Lights the dressed layout for the night, after every other piece is placed. First the lots: a cell
 * in a lot box where a hostile mob could spawn must stay at least as lit as before the pass (counted up
 * to {@code min}, the level from which none spawn), since lights taken up outside or scenery beside a
 * lot may have dimmed it; then the open ground and the tops of scenery: every spawnable cell outside the
 * lots gets {@code min} or more. A cell on the floor is lit by a floor light (glowstone under glass, or
 * flush with the floor where that does not reach) at the open spot within reach that covers the most
 * dark cells; a cell on top of scenery turns the block
 * it stands on into glowstone. What cannot be lit is listed in the log.
 */
final class Nightlight {
    /** How far from a dark cell a floor light may go: on open ground, and beside a lot for a cell inside it. */
    private static final int REACH = 5;
    private static final int LOT_REACH = 8;
    /** Where a floor light's glowstone sits: under a glass tile, or flush with the floor where that does not reach. */
    private static final int UNDER_GLASS = -1;
    private static final int FLUSH = 0;
    private static final int COVER = 5;
    private final Scenery scenery;
    private final Guard guard;
    private final Site site;
    private final Lighting before;
    private final int up;
    private final int min;
    private Lighting now;
    private int placed;

    Nightlight(Scenery scenery, Lighting before, int up, int min) {
        this.scenery = scenery;
        this.guard = scenery.guard;
        this.site = scenery.site;
        this.before = before;
        this.up = up;
        this.min = min;
    }

    void run() {
        now = new Lighting(site, guard, up);
        int f = guard.floor;
        int dimmed = 0;
        int lotsLeft = 0;
        for (int[] box : guard.boxes) {
            for (int x = box[0]; x <= box[3]; x++) {
                for (int z = box[2]; z <= box[5]; z++) {
                    for (int y = f + 1; y <= Math.min(box[4], f + up); y++) {
                        int want = Math.min(min, before.at(x, y, z));
                        if (now.spawnable(x, y, z) && Math.min(min, now.at(x, y, z)) < want) {
                            dimmed++;
                            if (!floorLight(x, z, y, want, LOT_REACH, UNDER_GLASS) && !floorLight(x, z, y, want, LOT_REACH, FLUSH)) {
                                lotsLeft++;
                                note("lot cell left dimmer", x, y, z);
                            }
                        }
                    }
                }
            }
        }
        int dark = 0;
        int left = 0;
        for (int x = guard.cx - guard.radius; x <= guard.cx + guard.radius; x++) {
            for (int z = guard.cz - guard.radius; z <= guard.cz + guard.radius; z++) {
                if (guard.isLot(x, z) && !guard.used(x, z)) {
                    continue;
                }
                for (int y = f + 1; y < f + up; y++) {
                    if (!now.dark(x, y, z, min) || guard.isLot(x, z) && y <= topOfLot(x, z)) {
                        continue;
                    }
                    dark++;
                    boolean lit = y == f + 1 ? floorLight(x, z, y, min, REACH, UNDER_GLASS)
                            || floorLight(x, z, y, min, REACH + 1, FLUSH) : stud(x, y - 1, z);
                    if (!lit) {
                        left++;
                        note("dark cell left", x, y, z);
                    }
                }
            }
        }
        scenery.log.add("night light: " + placed + " lights placed; " + dimmed + " lot cells dimmed by the pass (" + lotsLeft
                + " left), " + dark + " dark open cells (" + left + " left)");
    }

    private int topOfLot(int x, int z) {
        int top = 0;
        for (int[] b : guard.boxes) {
            if (x >= b[0] && x <= b[3] && z >= b[2] && z <= b[5]) {
                top = Math.max(top, b[4]);
            }
        }
        return top;
    }

    private void note(String what, int x, int y, int z) {
        if (scenery.log.size() < 400) {
            scenery.log.add(what + " at " + x + " " + y + " " + z + " (light " + now.at(x, y, z) + ")");
        }
    }

    /**
     * A floor light (its glowstone at {@code depth} from the floor) at the open spot within reach of
     * {@code (x, z)} that lights the most dark floor cells (the nearest spots once that has not been
     * enough, since scenery may stand between), until the cell at height {@code y} has {@code want};
     * false when none can.
     */
    private boolean floorLight(int x, int z, int y, int want, int reach, int depth) {
        for (int tries = 0; tries < 4 && Math.min(min, now.at(x, y, z)) < want; tries++) {
            int best = -1;
            int bx = 0;
            int bz = 0;
            for (int dx = -reach; dx <= reach; dx++) {
                for (int dz = -reach + Math.abs(dx); dz <= reach - Math.abs(dx); dz++) {
                    int px = x + dx;
                    int pz = z + dz;
                    if (15 - Math.abs(dx) - Math.abs(dz) - (y - guard.floor - depth) < want || !spot(px, pz)) {
                        continue;
                    }
                    int score = (tries < 2 ? cover(px, pz) * 16 : 0) + 16 - Math.abs(dx) - Math.abs(dz);
                    if (score > best) {
                        best = score;
                        bx = px;
                        bz = pz;
                    }
                }
            }
            if (best < 0) {
                return false;
            }
            int f = guard.floor;
            if (depth == UNDER_GLASS) {
                site.set(bx, f, bz, Site.GLASS, 0, true, "floor light");
            }
            site.set(bx, f + depth, bz, Site.GLOWSTONE, 0, true, "floor light");
            guard.use(bx, bz);
            now.raise(bx, f, bz, bx, f - 1, bz);
            placed++;
        }
        return Math.min(min, now.at(x, y, z)) >= want;
    }

    /** Floor a light may go into: no lot or road, nothing standing on it, not water or a light already. */
    private boolean spot(int x, int z) {
        int f = guard.floor;
        return !guard.isLot(x, z) && !guard.isRoad(x, z) && guard.refuse(x, f - 1, z, Site.GLOWSTONE) == null
                && !site.isLiquid(x, f - 1, z)
                && site.world.getBlock(x, f + 1, z) == Site.AIR && !site.isLiquid(x, f, z)
                && site.world.getBlock(x, f, z) != Site.GLASS && site.world.getBlock(x, f, z) != Site.GLOWSTONE;
    }

    private int cover(int px, int pz) {
        int n = 0;
        for (int dx = -COVER; dx <= COVER; dx++) {
            for (int dz = -COVER + Math.abs(dx); dz <= COVER - Math.abs(dx); dz++) {
                if (now.dark(px + dx, guard.floor + 1, pz + dz, min)) {
                    n++;
                }
            }
        }
        return n;
    }

    /** Turns the scenery block under a dark cell into glowstone. */
    private boolean stud(int x, int y, int z) {
        if (guard.refuse(x, y, z, Site.GLOWSTONE) != null || !guard.used(x, z)) {
            return false;
        }
        site.set(x, y, z, Site.GLOWSTONE, 0, true, "light stud");
        now.raise(x, y, z);
        placed++;
        return true;
    }
}
