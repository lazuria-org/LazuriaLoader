package lazuria.tests.accept.guest.together.evening;

/**
 * Better Than Wolves' lift: a pulley over an anchor on two platforms, wound up by the builder with a crank. The other player
 * stands on it, goes up with it and comes down again as nobody winds.
 */
final class LiftLeg implements Leg {
    private static final int Y = Workshop.Y;
    private static final int X = 20;
    private static final int Z = -16;
    private static final int[] PULLEY = {X, Y + 8, Z};
    private static final int[] CRANK = {X - 1, Y + 8, Z};
    private static final int ROPES = 8;
    private static final int TURNS = 12;

    @Override
    public String name() {
        return "lift";
    }

    @Override
    public void build(Workshop w) {
        w.h.then(() -> {
            w.book.raw(w.thing("item.fcHempFibers"), 2);
            w.book.reckon();
        });
        w.make("tile.fcPulley", 1);
        w.make("tile.fcPlatform", 2);
        w.make("tile.fcAnchor", 1);
        w.make("tile.fcHandCrank", 1);
        w.make("item.fcRopeItem", ROPES);
        w.h.then(() -> { // what it hangs from, and the loft of who winds
            w.h.scene(X, PULLEY[1] + 1, Z, 1, 0);
            w.h.scene(CRANK[0], CRANK[1] - 1, Z, 1, 0);
            for (int at = 0; at < 9; at++) {
                w.h.scene(X - 5 + at % 3, Y + 6, Z - 1 + at / 3, 1, 0);
            }
        });
        w.h.rest(5);
        w.stand(X - 2.5, Z + 3.5);
        w.set("tile.fcPlatform", X, Y, Z);
        w.set("tile.fcPlatform", X + 1, Y, Z);
        w.set("tile.fcAnchor", X, Y + 1, Z);
        up(w);
        w.set("tile.fcPulley", PULLEY[0], PULLEY[1], PULLEY[2], new int[] {X, PULLEY[1] + 1, Z}, 0);
        w.set("tile.fcHandCrank", CRANK[0], CRANK[1], CRANK[2]);
        w.fill(PULLEY, 0, "item.fcRopeItem", ROPES);
        w.h.rest(250);
        ride(w);
    }

    @Override
    public void again(Workshop w) {
        up(w);
        w.h.rest(60);
        ride(w);
    }

    private static void up(Workshop w) {
        w.h.then(() -> w.h.stand(Workshop.BUILDER, X - 3.5, Y + 7, Z + 0.5));
        w.h.rest(5);
    }

    private static void ride(Workshop w) {
        double[] high = {0.0, 0.0, 0.0};
        w.h.then(() -> {
            w.h.stand(Workshop.OTHER, X + 1.5, Y + 1, Z + 0.5);
            StringBuilder rope = new StringBuilder();
            for (int y = PULLEY[1]; y >= Y; y--) {
                rope.append(' ').append(w.h.world().getBlock(X, y, Z));
            }
            w.h.note("from the pulley down stand" + rope);
            w.emptyHand(Workshop.BUILDER);
        });
        w.h.rest(20);
        for (int i = 0; i < 20 * TURNS; i++) {
            w.h.then(() -> {
                if (w.h.world().getBlock(CRANK[0], CRANK[1], CRANK[2]) != 0
                        && w.h.world().getBlockMetadata(CRANK[0], CRANK[1], CRANK[2]) == 0) {
                    w.h.use(Workshop.BUILDER, CRANK[0], CRANK[1], CRANK[2], 1);
                }
                double host = feet(w);
                double own = own(w);
                if (host > high[0]) {
                    high[0] = host;
                    high[1] = own;
                }
                high[2] = Math.max(high[2], Math.abs(host - own));
            });
            w.h.rest(2);
        }
        w.h.then(() -> {
            if (high[0] > Y + 3) {
                w.h.ok("lift: it took the other player up to " + high[0] + ", its client " + high[1] + ", at most " + high[2] + " apart");
            } else {
                w.h.fail("wound up the lift has the other player at " + high[0] + ", its client " + high[1]);
            }
            if (high[2] > 1.0) {
                w.h.fail("the other player's client was " + high[2] + " from where the host has it on the lift");
            }
        });
        w.h.rest(400);
        w.h.then(() -> {
            if (feet(w) < high[0] - 2 && feet(w) > Y - 1 && Math.abs(feet(w) - own(w)) < 0.6) {
                w.h.ok("lift: it brought the other player down to " + feet(w));
            } else {
                w.h.fail("nobody winds, and the other player is at " + feet(w) + ", its client at " + own(w));
            }
        });
    }

    private static double feet(Workshop w) {
        return w.h.player(Workshop.OTHER).shape.minY;
    }

    private static double own(Workshop w) {
        return Double.parseDouble(w.h.act(Workshop.OTHER, "where").split("[, ]")[1]) - 1.62;
    }
}
