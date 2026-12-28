package lazuria.tests.accept.guest.together.evening;

/**
 * The Aether's two machines of its holystone: a freezer with icestone makes ice of a bucket of water, an enchanter with an
 * ambrosium shard makes gravitite ore enchanted. The other takes both out.
 */
final class AetherLeg implements Leg {
    private static final int Y = Workshop.Y;
    private static final int[] FREEZER = {-18, Y, 14};
    private static final int[] ENCHANTER = {-16, Y, 14};
    private static final int FUEL = 1;

    @Override
    public String name() {
        return "aether";
    }

    @Override
    public void build(Workshop w) {
        w.make("tile.Freezer", 1);
        w.make("tile.Enchanter", 1);
        w.stand(-16.5, 11.5);
        w.set("tile.Freezer", FREEZER[0], Y, FREEZER[2]);
        w.set("tile.Enchanter", ENCHANTER[0], Y, ENCHANTER[2]);
        run(w);
    }

    @Override
    public void again(Workshop w) {
        w.stand(-16.5, 11.5);
        run(w);
    }

    private static void run(Workshop w) {
        machine(w, FREEZER, "326:0", "tile.Icestone", "79:0");
        machine(w, ENCHANTER, "tile.GravititeOre", "item.AmbrosiumShard", "tile.EnchantedGravitite");
    }

    private static void machine(Workshop w, int[] at, String of, String fuel, String made) {
        w.fill(at, 0, of, 1);
        w.fill(at, FUEL, fuel, 2);
        w.h.until(1500, () -> w.holds(at, w.thing(made)) > 0, () -> w.h.fail("no " + made + " of " + of + " in 1500 ticks"));
        w.h.then(() -> {
            if (w.takes(Workshop.OTHER, at, w.thing(made)) == 1) {
                w.h.ok("aether: the other player took " + made + ", made of " + of);
            } else {
                w.h.fail("the other player took no " + made);
            }
        });
    }
}
