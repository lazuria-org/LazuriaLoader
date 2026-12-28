package lazuria.tests.accept.guest.together.evening;

import net.minecraft.entity.ItemEntity;

/** Better Than Wolves: a millstone turned by hand with a crank beside it grinds wheat to flour, which it throws out. */
final class WolvesLeg implements Leg {
    private static final int Y = Workshop.Y;
    private static final int[] MILL = {-18, Y, -4};
    private static final int[] CRANK = {-17, Y, -4};
    private static final String WHEAT = "296:0";
    private static final int GRINDS = 3;
    /** Ticks for one, and of one turn of the crank until it takes the next. */
    private static final int EACH = 200;
    private static final int TURN = 10;

    @Override
    public String name() {
        return "wolves";
    }

    @Override
    public void build(Workshop w) {
        w.make("tile.fcMillStone", 1);
        w.make("tile.fcHandCrank", 1);
        w.stand(-16.5, -1.5);
        w.set("tile.fcMillStone", MILL[0], Y, MILL[2]);
        w.set("tile.fcHandCrank", CRANK[0], Y, CRANK[2]);
        grind(w);
    }

    @Override
    public void again(Workshop w) {
        w.stand(-16.5, -1.5);
        grind(w);
    }

    private static void grind(Workshop w) {
        int[] before = {0};
        w.h.then(() -> before[0] = flour(w));
        w.fill(MILL, 0, WHEAT, GRINDS);
        for (int i = 0; i < 3 * GRINDS * EACH / TURN; i++) {
            w.h.then(() -> {
                if (w.holds(MILL, WHEAT) > 0 && w.h.world().getBlockMetadata(CRANK[0], Y, CRANK[2]) == 0) {
                    w.h.act(Workshop.BUILDER, "close");
                    w.h.use(Workshop.BUILDER, CRANK[0], Y, CRANK[2], 1);
                }
            });
            w.h.rest(TURN);
        }
        for (int i = 0; i < GRINDS; i++) { // it throws them out to any side
            w.h.then(() -> {
                int flour = Workshop.split(w.thing("item.fcFlour"))[0];
                for (Object each : w.h.world().entities) {
                    if (each instanceof ItemEntity && ((ItemEntity) each).item.id == flour && !((ItemEntity) each).removed) {
                        w.h.stand(Workshop.OTHER, ((ItemEntity) each).x, Y, ((ItemEntity) each).z);
                        return;
                    }
                }
            });
            w.h.rest(15);
        }
        w.h.then(() -> {
            int got = flour(w) - before[0];
            if (got == GRINDS) {
                w.h.ok("wolves: the millstone ground " + got + " wheat to flour, picked up");
            } else {
                w.h.fail("of " + GRINDS + " wheat the millstone keeps " + w.holds(MILL, WHEAT) + ", " + got + " flour was picked up");
            }
        });
    }

    private static int flour(Workshop w) {
        String flour = w.thing("item.fcFlour");
        return w.has(Workshop.OTHER, flour) + w.has(flour);
    }
}
