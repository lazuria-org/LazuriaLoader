package lazuria.tests.accept.guest.together.evening;

/**
 * An iron chest and one of the Nether that Beta mods bring: what one player lays in, the other takes out. Two of the
 * Nether's on one frequency are one store.
 */
final class BetaChestsLeg implements Leg {
    private static final int Y = Workshop.Y;
    private static final int[] IRON = {-6, Y, 5};
    private static final int[] GOLD = {-12, Y, 5};
    private static final int[] NEAR = {-8, Y, 5};
    private static final int[] FAR = {-10, Y, 5};
    private static final String STONE = "4:0";

    @Override
    public String name() {
        return "betachests";
    }

    @Override
    public String needs() {
        return "tile.r2NetherStorageBlock";
    }

    @Override
    public void build(Workshop w) {
        if (iron(w)) {
            w.make("blockGoldChest", 1); // of an iron one
            w.make("blockIronChest", 1);
        }
        w.make("tile.r2NetherStorageBlock", 2);
        w.stand(-8.5, 2.5);
        if (iron(w)) {
            w.set("blockIronChest", IRON[0], Y, IRON[2]);
            w.set("blockGoldChest", GOLD[0], Y, GOLD[2]);
        }
        w.set("tile.r2NetherStorageBlock", NEAR[0], Y, NEAR[2]);
        w.set("tile.r2NetherStorageBlock", FAR[0], Y, FAR[2]);
        through(w, 40);
        // what stays in them over the start
        if (iron(w)) {
            w.fill(IRON, 5, "3:0", 30);
            w.fill(GOLD, 7, "12:0", 20);
        }
    }

    /** Beside 1.2.5's copy of the iron chests Beta's stay out, and the nether storage is here alone. */
    private static boolean iron(Workshop w) {
        return w.there("blockIronChest");
    }

    @Override
    public void again(Workshop w) {
        w.stand(-8.5, 2.5);
        if (iron(w)) {
            kept(w, IRON, "3:0", 30);
            kept(w, GOLD, "12:0", 20);
        }
        through(w, 24);
    }

    private static void kept(Workshop w, int[] at, String thing, int count) {
        w.h.then(() -> {
            int got = w.takes(Workshop.OTHER, at, thing);
            if (got == count) {
                w.h.ok("betachests: the other player took the " + count + " kept at " + at[0] + " over the start");
            } else {
                w.h.fail("the chest at " + at[0] + " gave " + got + " of the " + count + " kept over the start");
            }
        });
    }

    private static void through(Workshop w, int count) {
        for (int[][] way : iron(w) ? new int[][][] {{IRON, IRON}, {GOLD, GOLD}, {NEAR, FAR}} : new int[][][] {{NEAR, FAR}}) {
            w.fill(way[0], 0, STONE, count);
            w.h.rest(5);
            w.h.then(() -> {
                int got = w.takes(Workshop.OTHER, way[1], STONE);
                if (got == count) {
                    w.h.ok("betachests: the other player took the " + count + " out of the one at " + way[1][0]);
                } else {
                    w.h.fail("the other player took " + got + " of " + count + " out of the chest at " + way[1][0]);
                }
            });
        }
    }
}
