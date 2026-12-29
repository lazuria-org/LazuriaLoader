package lazuria.tests.accept.guest.together.evening;

import lazuria.tests.accept.guest.together.evening.RecipeBook.At;

/** An alloy furnace, a lamp lit through red alloy wire by a switch, and a transposer that sends a chest's things by tube. */
final class RedPowerLeg implements Leg {
    private static final int Y = Workshop.Y;
    private static final int[] FURNACE = {4, Y, 1};
    private static final int[] LAMP = {13, Y, 6};
    private static final int[] WIRE = {14, Y, 6};
    private static final int[] SWITCH = {15, Y, 6};
    private static final int[] FROM = {13, Y, 9};
    private static final int[] TO = {17, Y, 9};
    private static final int[] PULSE = {14, Y, 8};
    private static final int PULSES = 3;
    private static final String STONE = "4:0";

    @Override
    public String name() {
        return "redpower";
    }

    @Override
    public String needs() {
        return "tile.rpafurnace";
    }

    @Override
    public void build(Workshop w) {
        w.make("tile.rpafurnace", 1);
        w.set("tile.rpafurnace", FURNACE[0], Y, FURNACE[2]);
        w.place(At.ALLOY_FURNACE, FURNACE[0], Y, FURNACE[2]);
        w.make("tile.rplamp.white", 1);
        w.make("136:256", 1);
        w.make("69:0", 2);
        w.make("54:0", 2);
        w.make("tile.rptranspose", 1);
        w.make("136:2048", 2);
        w.stand(15.5, 4.5);
        w.set("tile.rplamp.white", LAMP[0], Y, LAMP[2]);
        w.set("136:256", WIRE[0], Y, WIRE[2]);
        w.set("69:0", SWITCH[0], Y, SWITCH[2]);
        lamp(w);
        w.stand(11.5, 9.5);
        w.set("54:0", FROM[0], Y, FROM[2]);
        w.h.then(() -> w.h.act(Workshop.BUILDER, "aim 14.5 100 9.5"));
        w.h.rest(3);
        w.set("tile.rptranspose", FROM[0] + 1, Y, FROM[2]);
        w.set("136:2048", FROM[0] + 2, Y, FROM[2]);
        w.set("136:2048", FROM[0] + 3, Y, FROM[2]);
        w.set("54:0", TO[0], Y, TO[2]);
        w.set("69:0", PULSE[0], Y, PULSE[2]);
        tube(w);
    }

    @Override
    public void again(Workshop w) {
        w.stand(15.5, 4.5);
        lamp(w);
        w.stand(11.5, 9.5);
        tube(w);
    }

    private static void lamp(Workshop w) {
        int[] was = {0};
        w.h.then(() -> was[0] = w.h.world().getBlock(LAMP[0], Y, LAMP[2]));
        w.flip(SWITCH);
        w.h.rest(8);
        w.h.then(() -> {
            int is = w.h.world().getBlock(LAMP[0], Y, LAMP[2]);
            if (is == was[0]) {
                w.h.fail("the lamp stays block " + is + " as its switch turns");
            } else {
                w.h.ok("redpower: the switch turned the lamp from block " + was[0] + " to " + is);
            }
            w.seen(LAMP[0], Y, LAMP[2]);
            w.seen(WIRE[0], Y, WIRE[2]);
        });
    }

    private static void tube(Workshop w) {
        w.fill(FROM, 0, STONE, 12);
        int[] before = {0};
        w.h.then(() -> before[0] = w.holds(TO, STONE));
        for (int i = 0; i < PULSES; i++) { // one thing for each
            w.flip(PULSE);
            w.h.rest(20);
            w.flip(PULSE);
            w.h.rest(20);
        }
        w.h.until(200, () -> w.holds(TO, STONE) == before[0] + PULSES, () -> w.h.fail("the tube brought " + (w.holds(TO, STONE)
                - before[0]) + " of " + PULSES + ", " + w.holds(FROM, STONE) + " are left in the first chest"));
        w.h.then(() -> {
            w.h.stand(Workshop.OTHER, 17.5, Y, 7.5);
            int got = w.takes(Workshop.OTHER, TO, STONE);
            if (got > 0) {
                w.h.ok("redpower: the other player took " + got + " the tube brought");
            } else {
                w.h.fail("the other player took nothing out of the tube's chest");
            }
        });
    }
}
