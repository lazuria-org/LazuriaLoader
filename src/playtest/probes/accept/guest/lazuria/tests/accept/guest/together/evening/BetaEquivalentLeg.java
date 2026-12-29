package lazuria.tests.accept.guest.together.evening;

/**
 * Equivalent Exchange as Beta has it: a wall the philosopher's stone lays of what its player carries, before both
 * players, and an alchemical chest one fills and the other empties, which keeps its content over the start.
 */
final class BetaEquivalentLeg implements Leg {
    private static final int Y = Workshop.Y;
    private static final int[] ROCK = {6, Y - 1, -2};
    private static final int[] CHEST = {-14, Y, 5};
    private static final String IRON = "265:0";
    private static final String COBBLE = "4:0";
    private static final String STONE = "item.philStoneC";

    @Override
    public String name() {
        return "betaee";
    }

    @Override
    public String needs() {
        return STONE;
    }

    @Override
    public String[] keeps() {
        return new String[] {STONE};
    }

    @Override
    public void build(Workshop w) {
        w.make("tile.alChest", 1);
        w.make(STONE, 1);
        turn(w);
        w.stand(-13.5, 2.5);
        w.set("tile.alChest", CHEST[0], Y, CHEST[2]);
        w.fill(CHEST, 0, IRON, 12);
        w.h.rest(20);
    }

    @Override
    public void again(Workshop w) {
        turn(w);
        w.stand(-13.5, 2.5);
        w.h.then(() -> {
            w.seen(CHEST[0], CHEST[1], CHEST[2]);
            int got = w.takes(Workshop.OTHER, CHEST, IRON);
            if (got == 12) {
                w.h.ok("betaee: the other player took the 12 iron the chest kept over the start");
            } else {
                w.h.fail("the alchemical chest gave " + got + " of 12 iron after the start");
            }
        });
    }

    /** Used on the ground, the stone lays the block its player has most of, for redstone or for the block itself. */
    private static void turn(Workshop w) {
        w.stand(5.5, -4.5);
        int[] had = {0};
        w.h.then(() -> {
            w.have(COBBLE, 32);
            had[0] = w.has(COBBLE);
            w.hold(w.thing(STONE));
            w.h.use(Workshop.BUILDER, ROCK[0], ROCK[1], ROCK[2], 1);
        });
        w.h.rest(5);
        w.h.then(() -> {
            int laid = 0;
            for (int x = ROCK[0] - 2; x <= ROCK[0] + 2; x++) {
                for (int y = ROCK[1]; y <= ROCK[1] + 3; y++) {
                    for (int z = ROCK[2] - 2; z <= ROCK[2] + 2; z++) {
                        laid += w.h.world().getBlock(x, y, z) == 4 ? 1 : 0;
                        w.seen(x, y, z);
                    }
                }
            }
            if (laid == 0) {
                w.h.fail("the philosopher's stone laid no wall");
            } else {
                w.h.ok("betaee: the philosopher's stone laid " + laid + " stones of a wall, the builder has " + w.has(COBBLE) + " of " + had[0]);
            }
            w.same("having laid a wall");
        });
    }
}
