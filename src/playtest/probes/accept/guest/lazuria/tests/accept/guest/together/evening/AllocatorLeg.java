package lazuria.tests.accept.guest.together.evening;

/**
 * Pfaeff's allocator: at each turn of a lever it takes one thing out of the chest behind it into the one before it, and
 * only the kind a player laid in its filter, which stays there over the start.
 */
final class AllocatorLeg implements Leg {
    private static final int Y = Workshop.Y;
    private static final int[] FROM = {3, Y, 23};
    private static final int[] ALLOCATOR = {4, Y, 23};
    private static final int[] TO = {5, Y, 23};
    private static final int[] LEVER = {4, Y, 22};
    private static final String STONE = "4:0";
    private static final String DIRT = "3:0";
    private static final int TURNS = 3;

    @Override
    public String name() {
        return "allocator";
    }

    @Override
    public String needs() {
        return "tile.allocator";
    }

    @Override
    public void build(Workshop w) {
        w.make("tile.allocator", 1);
        w.make("54:0", 2);
        w.make("69:0", 1);
        w.stand(1.5, 23.5);
        w.set("54:0", FROM[0], Y, FROM[2]);
        w.h.then(() -> w.h.act(Workshop.BUILDER, "aim 6.5 100 23.5"));
        w.h.rest(3);
        w.set("tile.allocator", ALLOCATOR[0], Y, ALLOCATOR[2]);
        w.set("54:0", TO[0], Y, TO[2]);
        w.set("69:0", LEVER[0], Y, LEVER[2]);
        w.fill(ALLOCATOR, 0, STONE, 1);
        w.fill(FROM, 0, DIRT, 8);
        w.fill(FROM, 1, STONE, 8);
        turns(w);
    }

    @Override
    public void again(Workshop w) {
        w.stand(1.5, 23.5);
        turns(w);
    }

    private static void turns(Workshop w) {
        int[] before = {0, 0};
        w.h.then(() -> {
            before[0] = w.holds(FROM, STONE) + w.holds(TO, STONE);
            before[1] = w.holds(FROM, DIRT) + w.holds(TO, DIRT);
        });
        for (int i = 0; i < 2 * TURNS; i++) {
            w.flip(LEVER);
            w.h.rest(10);
        }
        w.h.then(() -> {
            int stones = w.holds(FROM, STONE) + w.holds(TO, STONE);
            int dirts = w.holds(FROM, DIRT) + w.holds(TO, DIRT);
            if (stones != before[0] || dirts != before[1]) {
                w.h.fail("the allocator made " + before[0] + " stones and " + before[1] + " dirt into " + stones + " and " + dirts);
            }
            int astray = w.holds(TO, DIRT);
            int got = w.takes(Workshop.OTHER, TO, STONE);
            if (got > 0 && astray == 0) {
                w.h.ok("allocator: the other player took the " + got + " stones it let through, and no dirt came");
            } else {
                w.h.fail("the allocator brought " + got + " stones and " + astray + " dirt, set to stone");
            }
        });
    }
}
