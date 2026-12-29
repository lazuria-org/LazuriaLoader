package lazuria.tests.accept.guest.together.evening;

import lazuria.tests.accept.guest.together.evening.RecipeBook.At;

/**
 * A coke oven of its 26 bricks, which bakes coke and fills a bucket with creosote; of that ties, rails of a rolling machine
 * and a powered rail that sends a cart off as its lever turns.
 */
final class RailcraftLeg implements Leg {
    private static final int Y = Workshop.Y;
    private static final int[] OVEN = {-12, Y, -12};
    private static final int[] FRONT = {-12, Y + 1, -11};
    private static final int[] ROLLING = {4, Y, -1};
    private static final int LINE = -15;
    private static final int START = -9;
    private static final int LENGTH = 10;
    private static final String BRICK = "utility.coke.oven";
    private static final String CREOSOTE = "item.item.creosote.bucket";
    private static final String COKE = "item.coalCoke";
    private static final String CART = "item.entity.cart.basic";

    @Override
    public String name() {
        return "railcraft";
    }

    @Override
    public String needs() {
        return "utility.coke.oven";
    }

    @Override
    public void build(Workshop w) {
        w.make(BRICK, 26);
        w.stand(-10.5, -9.5);
        for (int y = 0; y < 3; y++) {
            for (int at = 0; at < 9; at++) {
                int x = OVEN[0] - 1 + at % 3;
                int z = OVEN[2] - 1 + at / 3;
                if (y == 1 && at == 4) {
                    continue; // its heart is empty
                }
                if (y == 2 && at == 4) {
                    w.set(BRICK, x, Y + y, z, new int[] {x - 1, Y + y, z}, 5);
                } else {
                    w.set(BRICK, x, Y + y, z);
                }
            }
        }
        bake(w, 2);
        w.h.then(() -> { // the oven gives more of it, a bucket for two coal and five minutes: the next are had
            w.book.raw(w.thing(CREOSOTE), 3);
            w.book.reckon();
        });
        w.make("utility.rolling.machine", 1);
        w.set("utility.rolling.machine", ROLLING[0], Y, ROLLING[2]);
        w.place(At.ROLLING, ROLLING[0], Y, ROLLING[2]);
        w.make("27:0", 1);
        w.make("66:0", LENGTH - 1);
        w.make(CART, 1);
        w.make("69:0", 1);
        w.stand(-7.5, -13.5);
        w.h.then(() -> w.have("4:0", 1));
        w.set("4:0", START + 1, Y, LINE);
        for (int i = 0; i < LENGTH; i++) {
            w.set(i == 0 ? "27:0" : "66:0", START - i, Y, LINE);
        }
        w.set("69:0", START, Y, LINE + 1);
        w.h.then(() -> {
            if (w.hold(w.thing(CART))) {
                w.h.use(Workshop.BUILDER, START, Y, LINE, 1);
            }
        });
        w.h.rest(10);
        w.flip(new int[] {START, Y, LINE + 1});
        w.h.until(200, () -> cart(w) < START - 5, () -> w.h.fail("the cart stands at " + cart(w) + " after its lever turned"));
        w.h.rest(20);
        w.h.then(() -> w.h.ok("railcraft: the powered rail sent the cart from " + START + " to " + cart(w)));
    }

    @Override
    public void again(Workshop w) {
        w.stand(-10.5, -9.5);
        bake(w, 1);
        w.h.then(() -> {
            double x = cart(w);
            if (x > START) {
                w.h.fail("no cart is on the track after the start");
            } else {
                w.h.ok("railcraft: the cart is at " + x);
            }
        });
    }

    private static double cart(Workshop w) {
        for (Object each : w.h.world().entities) {
            net.minecraft.entity.Entity entity = (net.minecraft.entity.Entity) each;
            if (entity instanceof net.minecraft.entity.vehicle.MinecartEntity && !entity.removed) {
                return entity.x;
            }
        }
        return Double.MAX_VALUE;
    }

    private static void bake(Workshop w, int coal) {
        w.fill(FRONT, 0, Workshop.fuel(), coal);
        w.h.until(3300 * coal, () -> w.holds(FRONT, w.thing(COKE)) >= coal, () -> w.h.fail("the coke oven made "
                + w.holds(FRONT, w.thing(COKE)) + " coke of " + coal + " coal"));
        w.h.rest(10);
        w.h.then(() -> {
            int got = w.takes(Workshop.OTHER, FRONT, w.thing(COKE));
            if (got >= coal) {
                w.h.ok("railcraft: the other player took " + got + " coke");
            } else {
                w.h.fail("the other player took " + got + " coke");
            }
        });
        if (coal > 1) {
            w.make("325:0", 1);
            w.stand(-10.5, -9.5);
            w.fill(FRONT, 3, "325:0", 1);
            w.h.until(200, () -> w.holds(FRONT, w.thing(CREOSOTE)) > 0, () -> w.h.fail("the oven filled no bucket with creosote"));
            w.h.then(() -> {
                if (w.takes(Workshop.BUILDER, FRONT, w.thing(CREOSOTE)) > 0) {
                    w.h.ok("railcraft: a bucket of creosote out of the oven");
                }
            });
        }
    }
}
