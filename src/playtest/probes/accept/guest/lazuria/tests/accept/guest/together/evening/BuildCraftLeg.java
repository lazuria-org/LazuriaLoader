package lazuria.tests.accept.guest.together.evening;

/**
 * A mining well on a stirling engine whose stones come through pipes into a chest; then an assembly table with a laser on
 * four engines makes a chipset and of it a gate, which a pipe wears.
 */
final class BuildCraftLeg implements Leg {
    private static final int Y = Workshop.Y;
    private static final int[] WELL = {8, Y, -8};
    private static final int[] PIPE = {10, Y, -8};
    private static final int[] CHEST = {11, Y, -8};
    private static final int[] ENGINE = {8, Y, -7};
    private static final int[] LEVER = {8, Y, -6};
    private static final int[] LASER = {7, Y, 13};
    private static final int[] TABLE = {10, Y + 1, 13};
    private static final int[] MADE = {11, Y + 1, 13};
    /** How many stones are waited for. */
    private static final int FIRST = 3;
    private static final String STONE = "4:0";
    private static final String GATE = "item.pipeGate.0";
    private static final int[][] SIDES = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};

    @Override
    public String name() {
        return "buildcraft";
    }

    @Override
    public String needs() {
        return "tile.assemblyTableBlock";
    }

    @Override
    public void build(Workshop w) {
        w.make("tile.miningWellBlock", 1);
        w.make("tile.engineStone", 5);
        w.make("item.PipeItemsCobblestone", 2);
        w.make("54:0", 2);
        w.make("69:0", 5);
        w.stand(10.5, -5.5);
        w.set("tile.miningWellBlock", WELL[0], Y, WELL[2]);
        w.set("item.PipeItemsCobblestone", WELL[0] + 1, Y, WELL[2]);
        w.set("item.PipeItemsCobblestone", PIPE[0], Y, PIPE[2]);
        w.set("54:0", CHEST[0], Y, CHEST[2]);
        w.set("tile.engineStone", ENGINE[0], Y, ENGINE[2]);
        w.set("69:0", LEVER[0], Y, LEVER[2]);
        w.fill(ENGINE, 0, Workshop.fuel(), 4);
        w.flip(LEVER);
        well(w, FIRST);
        w.make("tile.laserBlock", 1);
        w.make("tile.assemblyTableBlock", 1);
        w.stand(9.5, 10.5);
        w.set("tile.laserBlock", LASER[0], Y, LASER[2]);
        for (int[] side : SIDES) {
            w.set("tile.engineStone", LASER[0] + side[0], Y, LASER[2] + side[1]);
            w.set("69:0", LASER[0] + 2 * side[0], Y, LASER[2] + 2 * side[1]);
        }
        w.h.then(() -> w.have(STONE, 2));
        w.set(STONE, TABLE[0], Y, TABLE[2]);
        w.set(STONE, MADE[0], Y, MADE[2]);
        w.set("tile.assemblyTableBlock", TABLE[0], TABLE[1], TABLE[2]);
        w.set("54:0", MADE[0], MADE[1], MADE[2]);
        assemble(w, "331:0", "item.redstoneChipset.0", true);
        assemble(w, "item.redstoneChipset.0", GATE, true);
        w.stand(10.5, -5.5);
        w.h.then(() -> {
            if (w.hold(w.thing(GATE))) {
                w.h.use(Workshop.BUILDER, PIPE[0], Y, PIPE[2], 1);
            }
        });
        w.h.rest(5);
        gate(w);
    }

    @Override
    public void again(Workshop w) {
        w.stand(10.5, -5.5);
        w.fill(ENGINE, 0, Workshop.fuel(), 4);
        well(w, 0); // by now it is at the bedrock
        gate(w);
        w.stand(9.5, 10.5);
        assemble(w, "331:0", "item.redstoneChipset.0", false); // the table keeps what was picked
    }

    private static void well(Workshop w, int more) {
        int[] before = {0};
        w.h.then(() -> before[0] = w.holds(CHEST, STONE));
        w.h.until(3000, () -> w.holds(CHEST, STONE) >= before[0] + more, () -> w.h.fail("the mining well brought "
                + (w.holds(CHEST, STONE) - before[0]) + " cobblestones into the chest"));
        w.h.then(() -> {
            int got = w.takes(Workshop.OTHER, CHEST, STONE);
            if (got > 0) {
                w.h.ok("buildcraft: the other player took " + got + " cobblestones the mining well dug");
            } else {
                w.h.fail("the other player took nothing out of the mining well's chest");
            }
        });
    }

    /** Lays the thing on the assembly table, picks the first of what it can make and waits for the lasers. */
    private static void assemble(Workshop w, String of, String made, boolean pick) {
        for (int[] side : SIDES) {
            w.fill(new int[] {LASER[0] + side[0], Y, LASER[2] + side[1]}, 0, Workshop.fuel(), 6);
        }
        w.fill(TABLE, 0, of, 1);
        w.h.then(() -> w.open(Workshop.BUILDER, TABLE));
        w.h.rest(20);
        w.h.then(() -> {
            if (pick) {
                w.h.act(Workshop.BUILDER, "mouse 55 -59 0"); // a second click there takes the pick back
            }
            w.h.act(Workshop.BUILDER, "close");
        });
        lasers(w);
        w.h.until(9000, () -> w.holds(MADE, w.thing(made)) > 0, () -> w.h.fail("the assembly table made no " + made + " of " + of));
        lasers(w);
        w.h.then(() -> {
            if (w.takes(Workshop.BUILDER, MADE, w.thing(made)) > 0) {
                w.h.ok("buildcraft: the assembly table made " + made);
            }
        });
    }

    private static void lasers(Workshop w) {
        for (int[] side : SIDES) {
            w.flip(new int[] {LASER[0] + 2 * side[0], Y, LASER[2] + 2 * side[1]});
        }
    }

    /** Both open the gate on the pipe. */
    private static void gate(Workshop w) {
        for (int guest : new int[] {Workshop.BUILDER, Workshop.OTHER}) {
            w.h.then(() -> {
                w.open(guest, PIPE);
                w.h.ok("buildcraft: guest " + guest + " has " + w.h.player(guest).menu.getClass().getSimpleName() + " of the gate open");
                w.h.act(guest, "close");
            });
            w.h.rest(2);
        }
    }
}
