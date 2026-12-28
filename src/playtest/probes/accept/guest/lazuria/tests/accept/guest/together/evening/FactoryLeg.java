package lazuria.tests.accept.guest.together.evening;

/** MineFactory's harvester, which cuts the ripe wheat before it into the chest beside it each time its lever turns on. */
final class FactoryLeg implements Leg {
    private static final int Y = Workshop.Y;
    private static final int[] HARVESTER = {18, Y, -6};
    private static final int[] CHEST = {18, Y, -5};
    private static final int[] SWITCH = {17, Y, -6};
    private static final String WHEAT = "296:0";
    private static final int RIPE = 7;

    @Override
    public String name() {
        return "minefactory";
    }

    @Override
    public void build(Workshop w) {
        w.make("factoryHarvesterItem", 1);
        w.make("54:0", 1);
        w.make("69:0", 1);
        w.stand(15.5, -5.5);
        w.set("factoryHarvesterItem", HARVESTER[0], Y, HARVESTER[2]);
        w.set("54:0", CHEST[0], Y, CHEST[2]);
        w.set("69:0", SWITCH[0], Y, SWITCH[2]);
        harvest(w);
    }

    @Override
    public void again(Workshop w) {
        w.stand(15.5, -5.5);
        harvest(w);
    }

    /** The wheat stands on every side of it, as the way it looks is the builder's. */
    private static void harvest(Workshop w) {
        w.h.then(() -> {
            for (int x = HARVESTER[0] - 2; x <= HARVESTER[0] + 2; x++) {
                for (int z = HARVESTER[2] - 3; z <= HARVESTER[2] + 3; z++) {
                    if (w.h.world().getBlock(x, Y, z) == 0) {
                        w.h.scene(x, Y - 1, z, 60, RIPE);
                        w.h.scene(x, Y, z, 59, RIPE);
                    }
                }
            }
        });
        for (int i = 0; i < 6; i++) {
            w.flip(SWITCH);
            w.h.rest(10);
        }
        w.h.then(() -> {
            int got = w.takes(Workshop.OTHER, CHEST, WHEAT);
            if (got > 0) {
                w.h.ok("minefactory: the other player took " + got + " wheat out of the harvester's chest");
            } else {
                w.h.fail("the harvester brought no wheat into the chest beside it");
            }
        });
    }
}
