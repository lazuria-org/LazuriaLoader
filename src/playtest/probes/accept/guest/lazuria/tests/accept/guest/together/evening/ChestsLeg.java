package lazuria.tests.accept.guest.together.evening;

/** An iron chest and two ender chests of one colour: what one player lays in the first, the other takes out. */
final class ChestsLeg implements Leg {
    private static final int Y = Workshop.Y;
    private static final int[] IRON = {-6, Y, 5};
    private static final int[] NEAR = {-8, Y, 5};
    private static final int[] FAR = {-10, Y, 5};
    private static final String STONE = "4:0";

    @Override
    public String name() {
        return "chests";
    }

    @Override
    public String needs() {
        return "tile.enderchest";
    }

    @Override
    public void build(Workshop w) {
        w.make("IRON", 1);
        w.make("tile.enderchest", 2);
        w.stand(-7.5, 2.5);
        w.set("IRON", IRON[0], Y, IRON[2]);
        w.set("tile.enderchest", NEAR[0], Y, NEAR[2]);
        w.set("tile.enderchest", FAR[0], Y, FAR[2]);
        through(w, 40);
    }

    @Override
    public void again(Workshop w) {
        w.stand(-7.5, 2.5);
        through(w, 24);
    }

    private static void through(Workshop w, int count) {
        for (int[][] way : new int[][][] {{IRON, IRON}, {NEAR, FAR}}) {
            w.fill(way[0], 0, STONE, count);
            w.h.rest(5);
            w.h.then(() -> {
                int got = w.takes(Workshop.OTHER, way[1], STONE);
                if (got == count) {
                    w.h.ok("chests: the other player took the " + count + " out of the one at " + way[1][0]);
                } else {
                    w.h.fail("the other player took " + got + " of " + count + " out of the chest at " + way[1][0]);
                }
            });
        }
    }
}
