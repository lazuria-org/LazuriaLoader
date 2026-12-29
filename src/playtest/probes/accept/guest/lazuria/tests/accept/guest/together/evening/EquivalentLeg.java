package lazuria.tests.accept.guest.together.evening;

/** The philosopher's stone, and with it a stone under the feet turned to cobblestone, as both players see. */
final class EquivalentLeg implements Leg {
    private static final int Y = Workshop.Y;
    private static final int[] ROCK = {6, Y - 1, -2};

    @Override
    public String name() {
        return "ee2";
    }

    @Override
    public String needs() {
        return "item.philStone";
    }

    @Override
    public void build(Workshop w) {
        w.make("item.philStone", 1);
        turn(w);
    }

    @Override
    public String[] keeps() {
        return new String[] {"item.philStone"};
    }

    @Override
    public void again(Workshop w) {
        turn(w);
    }

    private static void turn(Workshop w) {
        w.stand(5.5, -4.5);
        int[] was = {0};
        w.h.then(() -> {
            was[0] = w.h.world().getBlock(ROCK[0], ROCK[1], ROCK[2]);
            w.hold(w.thing("item.philStone"));
            w.h.use(Workshop.BUILDER, ROCK[0], ROCK[1], ROCK[2], 1);
        });
        w.h.rest(5);
        w.h.then(() -> {
            int is = w.h.world().getBlock(ROCK[0], ROCK[1], ROCK[2]);
            if (is == was[0]) {
                w.h.fail("the philosopher's stone leaves block " + was[0] + " as it is");
            } else {
                w.h.ok("ee2: the philosopher's stone turned block " + was[0] + " into " + is);
            }
            w.seen(ROCK[0], ROCK[1], ROCK[2]);
        });
    }
}
