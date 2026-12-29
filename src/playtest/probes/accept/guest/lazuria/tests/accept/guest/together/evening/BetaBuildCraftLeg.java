package lazuria.tests.accept.guest.together.evening;

/**
 * BuildCraft as Beta has it: a mining well on a stirling engine whose stones go through pipes into a chest, a diamond pipe
 * both players set in its screen, which sorts what a wooden pipe takes out of a chest.
 */
final class BetaBuildCraftLeg implements Leg {
    private static final int Y = Workshop.Y;
    private static final String STONE = "4:0";
    private static final String DIRT = "3:0";
    private static final String PIPE = "tile.cobblestonePipe";
    private static final int[] WELL = {8, Y, -8};
    private static final int[] CHEST = {11, Y, -8};
    private static final int[] ENGINE = {8, Y, -7};
    private static final int[] LEVER = {8, Y, -6};
    private static final int[] FROM = {8, Y, 13};
    private static final int[] TAKES = {9, Y, 13};
    private static final int[] PULLS = {9, Y + 1, 13};
    private static final int[] SORTS = {11, Y, 13};
    private static final int[] STONES = {11, Y, 15};
    private static final int[] DIRTS = {11, Y, 11};
    private static final int[] SWITCH = {9, Y + 2, 14};
    /** What the switch stands on: an engine has no top to stand on, and is moved by a powered stone beside it. */
    private static final int[] POST = {9, Y, 14};
    private static final int FIRST = 3;
    private static final int SENT = 6;

    @Override
    public String name() {
        return "betabuildcraft";
    }

    @Override
    public String needs() {
        return PIPE;
    }

    @Override
    public void build(Workshop w) {
        w.make("tile.miningWellBlock", 1);
        w.make("tile.engineStone", 2);
        w.make(PIPE, 6);
        w.make("tile.woodenPipe", 1);
        w.make("tile.diamondPipe", 1);
        w.make("54:0", 4);
        w.make("69:0", 2);
        w.stand(10.5, -5.5);
        w.set("tile.miningWellBlock", WELL[0], Y, WELL[2]);
        w.set(PIPE, WELL[0] + 1, Y, WELL[2]);
        w.set(PIPE, WELL[0] + 2, Y, WELL[2]);
        w.set("54:0", CHEST[0], Y, CHEST[2]);
        w.set("tile.engineStone", ENGINE[0], Y, ENGINE[2]);
        w.set("69:0", LEVER[0], Y, LEVER[2]);
        w.fill(ENGINE, 0, Workshop.fuel(), 4);
        w.flip(LEVER);
        well(w, FIRST);
        w.stand(12.5, 9.5);
        w.set("54:0", FROM[0], Y, FROM[2]);
        w.set("tile.woodenPipe", TAKES[0], Y, TAKES[2]);
        w.set(PIPE, TAKES[0] + 1, Y, TAKES[2]);
        w.set("tile.diamondPipe", SORTS[0], Y, SORTS[2]);
        w.set(PIPE, SORTS[0], Y, SORTS[2] + 1);
        w.set(PIPE, SORTS[0], Y, SORTS[2] - 1);
        w.set("54:0", STONES[0], Y, STONES[2]);
        w.set("54:0", DIRTS[0], Y, DIRTS[2]);
        w.set("tile.engineStone", PULLS[0], PULLS[1], PULLS[2], TAKES, 1);
        w.h.then(() -> w.have(STONE, 2));
        w.set(STONE, POST[0], Y, POST[2]);
        w.set(STONE, POST[0], Y + 1, POST[2]);
        w.set("69:0", SWITCH[0], SWITCH[1], SWITCH[2]);
        filter(w);
        sort(w);
    }

    @Override
    public void again(Workshop w) {
        w.stand(10.5, -5.5);
        w.fill(ENGINE, 0, Workshop.fuel(), 2);
        well(w, 0); // by now it is at the bedrock
        w.stand(12.5, 9.5);
        sort(w);
    }

    private static void well(Workshop w, int more) {
        int[] before = {0};
        w.h.then(() -> before[0] = w.holds(CHEST, STONE));
        w.h.until(3000, () -> w.holds(CHEST, STONE) >= before[0] + more, () -> w.h.fail("the mining well brought "
                + (w.holds(CHEST, STONE) - before[0]) + " cobblestones into the chest"));
        w.h.then(() -> {
            int got = w.takes(Workshop.OTHER, CHEST, STONE);
            if (got > 0) {
                w.h.ok("betabuildcraft: the other player took " + got + " cobblestones the mining well dug");
            } else {
                w.h.fail("the other player took nothing out of the mining well's chest");
            }
        });
    }

    /**
     * The diamond pipe's nine places for each side: one player names stone for the south, the other dirt for the north,
     * each in the pipe's screen while the other has it open too.
     */
    private static void filter(Workshop w) {
        w.h.then(() -> {
            w.have(STONE, 1);
            w.have(DIRT, 1);
            w.open(Workshop.BUILDER, SORTS);
            w.open(Workshop.OTHER, SORTS);
            w.put(STONE, 27, 1, w.own(Workshop.BUILDER));
            w.putBack(w.own(Workshop.BUILDER));
            w.same("with stone in the diamond pipe");
        });
        w.h.rest(3);
        w.h.then(() -> {
            String other = w.h.seesOther(Workshop.OTHER);
            if (other == null) {
                w.h.ok("betabuildcraft: the other player sees the pipe's stone on its open screen");
            } else {
                w.h.fail("the other player sees otherwise in the diamond pipe: " + other);
            }
            w.h.act(Workshop.OTHER, "close");
            w.put(DIRT, 18, 1, w.own(Workshop.BUILDER));
            w.putBack(w.own(Workshop.BUILDER));
            w.same("with dirt in the diamond pipe");
            w.h.act(Workshop.BUILDER, "close");
        });
        w.h.rest(3);
    }

    private static void sort(Workshop w) {
        w.fill(FROM, 0, STONE, SENT);
        w.fill(FROM, 1, DIRT, SENT);
        w.fill(PULLS, 0, Workshop.fuel(), 2);
        int[] before = {0, 0};
        w.h.then(() -> {
            before[0] = w.holds(STONES, STONE);
            before[1] = w.holds(DIRTS, DIRT);
        });
        w.flip(SWITCH);
        w.h.until(2400, () -> w.holds(STONES, STONE) + w.holds(DIRTS, DIRT) + w.holds(STONES, DIRT) + w.holds(DIRTS, STONE)
                >= before[0] + before[1] + 2 * SENT, () -> w.h.note("not all came through in 2400 ticks"));
        w.flip(SWITCH);
        w.h.rest(5);
        w.h.then(() -> {
            int stones = w.takes(Workshop.OTHER, STONES, STONE);
            int dirts = w.takes(Workshop.OTHER, DIRTS, DIRT);
            if (stones == SENT && dirts == SENT) {
                w.h.ok("betabuildcraft: the diamond pipe sorted " + stones + " stones and " + dirts + " dirt");
            } else {
                w.h.fail("the diamond pipe brought " + stones + " stones and " + dirts + " dirt of " + SENT + " each, "
                        + w.holds(FROM, STONE) + " and " + w.holds(FROM, DIRT) + " are left, astray " + w.holds(DIRTS, STONE)
                        + " and " + w.holds(STONES, DIRT));
            }
        });
    }
}
