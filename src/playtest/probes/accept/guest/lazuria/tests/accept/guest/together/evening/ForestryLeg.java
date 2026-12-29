package lazuria.tests.accept.guest.together.evening;

import net.minecraft.item.ItemStack;

/**
 * A carpenter on a stirling engine, fed by hand with its pattern laid in its screen, makes crates of logs and water; a hive
 * dug with a scoop gives the bees of an apiary, which make a queen.
 */
final class ForestryLeg implements Leg {
    private static final int Y = Workshop.Y;
    private static final int[] CARPENTER = {-12, Y, 8};
    private static final int[] ENGINE = {-11, Y, 8};
    private static final int[] LEVER = {-10, Y, 8};
    private static final int[] HIVE = {-14, Y, 12};
    private static final int[] APIARY = {-11, Y, 13};
    /** The place of a can or bucket in the carpenter; what it works on follows. */
    private static final int CAN = 11;
    private static final int HIVES = 6;
    private static final String LOG = "17:0";
    private static final String CRATE = "item.crate";

    @Override
    public String name() {
        return "forestry";
    }

    @Override
    public String needs() {
        return "item.peat";
    }

    @Override
    public void build(Workshop w) {
        w.make("tile.machine.5", 1);
        w.make("tile.engineStone", 1);
        w.make("69:0", 1);
        w.stand(-11.5, 5.5);
        w.set("tile.machine.5", CARPENTER[0], Y, CARPENTER[2]);
        w.set("tile.engineStone", ENGINE[0], Y, ENGINE[2]);
        w.set("69:0", LEVER[0], Y, LEVER[2]);
        w.fill(ENGINE, 0, Workshop.fuel(), 8);
        w.flip(LEVER);
        w.fill(CARPENTER, CAN, "326:0", 1);
        w.fill(CARPENTER, CAN + 1, LOG, 16);
        pattern(w);
        crates(w);
        w.make("item.scoop", 1);
        w.make("tile.machine.7", 1);
        bees(w);
    }

    @Override
    public void again(Workshop w) {
        w.stand(-11.5, 5.5);
        w.fill(ENGINE, 0, Workshop.fuel(), 4);
        w.fill(CARPENTER, CAN, "326:0", 1);
        w.fill(CARPENTER, CAN + 1, LOG, 16);
        crates(w);
        w.stand(-11.5, 10.5);
        w.h.then(() -> queen(w));
    }

    /** Four logs crosswise, as Forestry's own recipe for crates has them. */
    private static void pattern(Workshop w) {
        w.h.then(() -> {
            w.have(LOG, 4);
            w.open(Workshop.BUILDER, CARPENTER);
            w.h.act(Workshop.BUILDER, "click " + w.find(LOG, w.own(Workshop.BUILDER)) + " 0 false");
            for (int slot : new int[] {23, 25, 27, 29}) { // each shows the log it is clicked with and takes none
                w.h.act(Workshop.BUILDER, "click " + slot + " 0 false");
            }
            w.putBack(w.own(Workshop.BUILDER));
            w.h.note("the carpenter's menu: " + w.h.act(Workshop.BUILDER, "slots"));
            w.same("with the carpenter's pattern laid");
            w.h.act(Workshop.BUILDER, "close");
        });
    }

    private static void crates(Workshop w) {
        w.h.until(3000, () -> w.holds(CARPENTER, w.thing(CRATE)) > 0, () -> w.h.fail("the carpenter made no crate"));
        w.h.then(() -> {
            int got = w.takes(Workshop.OTHER, CARPENTER, w.thing(CRATE));
            if (got > 0) {
                w.h.ok("forestry: the other player took " + got + " crates out of the carpenter");
            } else {
                w.h.fail("the other player took no crate out of the carpenter");
            }
        });
    }

    private static void bees(Workshop w) {
        w.stand(-11.5, 10.5);
        w.h.then(() -> {
            for (int[] at : new int[][] {{-13, 14}, {-9, 14}, {-13, 15}, {-9, 15}}) {
                w.h.scene(at[0], Y - 1, at[1], 2, 0);
                w.h.scene(at[0], Y, at[1], at[1] == 14 ? 37 : 38, 0);
            }
        });
        hive(w, HIVES);
        w.stand(-11.5, 10.5);
        w.set("tile.machine.7", APIARY[0], Y, APIARY[2]);
        w.h.then(() -> {
            int[] of = {0, 0};
            for (ItemStack stack : w.h.player(Workshop.BUILDER).inventory.items) {
                String name = stack == null ? "" : String.valueOf(stack.getItem().getTranslationKey(stack));
                for (int i = 0; i < 2; i++) {
                    if (name.startsWith(i == 0 ? "item.beePrincess" : "item.beeDrone") && of[i]++ == 0) {
                        w.fill(APIARY, i, Workshop.key(stack), 1);
                    }
                }
            }
            if (of[0] == 0 || of[1] == 0) {
                w.h.fail("the hive gave " + of[0] + " princesses and " + of[1] + " kinds of drones");
            }
            w.h.rest(300);
            w.h.then(() -> queen(w));
        });
    }

    /** Digs one more hive until a drone was in one: not each has one. */
    private static void hive(Workshop w, int most) {
        w.h.then(() -> { // the hive, by the name Forestry gave it, is the world's own, as the flowers
            w.h.scene(HIVE[0], HIVE[1], HIVE[2], Integer.parseInt(w.thing("tile.oreCopper.1").split(":")[0]), 1);
            w.h.stand(Workshop.BUILDER, -11.5, Y, 10.5);
            w.hold(w.thing("item.scoop"));
        });
        w.h.rest(10);
        w.dig(HIVE[0], HIVE[1], HIVE[2], 200);
        w.h.rest(15);
        w.h.then(() -> w.h.stand(Workshop.BUILDER, HIVE[0] + 0.5, Y, HIVE[2] + 0.5));
        w.h.rest(20);
        w.h.then(() -> {
            boolean drone = false;
            for (ItemStack stack : w.h.player(Workshop.BUILDER).inventory.items) {
                drone |= stack != null && String.valueOf(stack.getItem().getTranslationKey(stack)).startsWith("item.beeDrone");
            }
            if (!drone && most > 1) {
                hive(w, most - 1);
            }
        });
    }

    private static void queen(Workshop w) {
        ItemStack bee = ((net.minecraft.inventory.Inventory) w.h.world().getBlockEntity(APIARY[0], APIARY[1], APIARY[2])).getItem(0);
        String name = bee == null ? "nothing" : String.valueOf(bee.getItem().getTranslationKey(bee));
        if (name.startsWith("item.beeQueen")) {
            w.h.ok("forestry: the apiary has its queen, " + Workshop.key(bee));
        } else {
            w.h.fail("the apiary has " + name + " in its queen's place");
        }
        w.open(Workshop.OTHER, APIARY);
        w.h.act(Workshop.OTHER, "close");
        w.seen(APIARY[0], APIARY[1], APIARY[2]);
    }
}
