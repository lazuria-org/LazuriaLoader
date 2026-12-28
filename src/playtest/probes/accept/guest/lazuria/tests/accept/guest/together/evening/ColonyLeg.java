package lazuria.tests.accept.guest.together.evening;

import net.minecraft.entity.Entity;

/**
 * MineColony: a town hall draws settlers, one of them moves into a house, takes up the lumberjack's hut and brings the wood
 * of the trees about into its chest, out of which the other player takes it. Both see the worker.
 */
final class ColonyLeg implements Leg {
    private static final int Y = Workshop.Y;
    private static final int[] FIELD = {-14, -52, 14, -28};
    private static final int[] HALL = {-4, Y, -36};
    private static final int[] HUT = {4, Y, -36};
    private static final int[] HOUSE = {-9, Y, -34};
    private static final int[][] TREES = {{-6, -44}, {0, -45}, {6, -44}, {10, -40}, {-10, -40}};
    private static final String WORKER = "EntityLumberjack";
    private static final String LOG = "17:0";
    private static final long MORNING = 1000L;
    /** A settler comes with one chance of five each hundred ticks. */
    private static final int SETTLING = 8000;

    @Override
    public String name() {
        return "colony";
    }

    @Override
    public void build(Workshop w) {
        w.make("tile.hutTownhall", 1);
        w.make("tile.hutLumberjack", 1);
        w.make("tile.hutCitizen", 1);
        w.make("258:0", 1);
        w.h.then(() -> { // the land and its trees are the world's own
            for (int x = FIELD[0]; x <= FIELD[2]; x++) {
                for (int z = FIELD[1]; z <= FIELD[3]; z++) {
                    w.h.scene(x, Y - 2, z, 3, 0);
                    w.h.scene(x, Y - 1, z, 2, 0);
                }
            }
            for (int[] tree : TREES) {
                w.h.scene(tree[0], Y - 1, tree[1], 3, 0);
                for (int y = 0; y < 5; y++) {
                    w.h.scene(tree[0], Y + y, tree[1], 17, 0);
                }
                for (int at = 0; at < 9; at++) {
                    for (int y = 4; y < 6; y++) {
                        if (at != 4 || y == 5) {
                            w.h.scene(tree[0] - 1 + at % 3, Y + y, tree[1] - 1 + at / 3, 18, 0);
                        }
                    }
                }
            }
            w.h.world().setTime(MORNING);
        });
        w.stand(0.5, -33.5);
        w.set("tile.hutTownhall", HALL[0], Y, HALL[2]);
        w.set("tile.hutLumberjack", HUT[0], Y, HUT[2]);
        w.stand(-6.5, -31.5);
        w.set("tile.hutCitizen", HOUSE[0], Y, HOUSE[2]);
        w.h.then(() -> { // what the colony's builder makes about them over days
            for (int[] at : new int[][] {HALL, HUT, HOUSE}) {
                Mods.call(w.h.world().getBlockEntity(at[0], at[1], at[2]), "setBuildingLevel", 1);
            }
        });
        w.stand(0.5, -33.5);
        w.fill(HUT, 0, "258:0", 1);
        w.h.until(SETTLING, () -> worker(w) != null, () -> w.h.fail("no settler took up the lumberjack's hut in " + SETTLING
                + " ticks, " + settlers(w) + " are there"));
        working(w);
    }

    @Override
    public void again(Workshop w) {
        w.stand(0.5, -33.5);
        w.h.rest(100);
        working(w);
    }

    private static void working(Workshop w) {
        w.h.rest(20);
        w.h.then(() -> {
            if (worker(w) == null) {
                w.h.fail("the lumberjack is not there");
                return;
            }
            for (int guest : new int[] {Workshop.BUILDER, Workshop.OTHER}) {
                if (!w.h.act(guest, "entities").contains(WORKER)) {
                    w.h.fail("guest " + guest + " does not see the lumberjack at " + worker(w).x + " " + worker(w).z);
                }
            }
        });
        w.h.until(SETTLING, () -> w.holds(HUT, LOG) > 0, () -> w.h.fail("the lumberjack brought no wood in " + SETTLING + " ticks"));
        w.h.then(() -> {
            int got = w.takes(Workshop.OTHER, HUT, LOG);
            if (got > 0) {
                w.h.ok("colony: the other player took " + got + " logs out of the lumberjack's hut, " + settlers(w) + " settlers are there");
            } else {
                w.h.fail("the other player took no wood out of the lumberjack's hut");
            }
        });
    }

    private static Entity worker(Workshop w) {
        for (Object each : w.h.world().entities) {
            if (each.getClass().getName().endsWith(WORKER) && !((Entity) each).removed) {
                return (Entity) each;
            }
        }
        return null;
    }

    private static long settlers(Workshop w) {
        long out = 0;
        for (Object each : w.h.world().entities) {
            out += Mods.type("EntityCitizen").isInstance(each) ? 1 : 0;
        }
        return out;
    }
}
