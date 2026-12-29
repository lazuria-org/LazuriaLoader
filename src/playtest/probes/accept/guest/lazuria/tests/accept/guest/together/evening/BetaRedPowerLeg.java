package lazuria.tests.accept.guest.together.evening;

/**
 * RedPower as Beta has it: a lamp lit through red alloy wire by a lever, and a second one through a NOT gate and a toggle
 * latch, which keeps its side over the host's start. Both players see each.
 */
final class BetaRedPowerLeg implements Leg {
    private static final int Y = Workshop.Y;
    private static final String WIRE = "117:256";
    private static final int[] LAMP = {13, Y, 6};
    private static final int[] LEVER = {15, Y, 6};
    private static final int LATCH_Z = 9;
    private static final int[] BUTTON = {13, Y, LATCH_Z};
    private static final int[] LATCH = {14, Y, LATCH_Z};
    private static final int[] SHOWS = {15, Y, LATCH_Z};

    @Override
    public String name() {
        return "betaredpower";
    }

    @Override
    public String needs() {
        return "tile.irtoggle";
    }

    @Override
    public void build(Workshop w) {
        w.make("tile.rplamp.white", 2);
        w.make(WIRE, 2);
        w.make("tile.irtoggle", 1); // of a lever
        w.make("69:0", 2);
        w.stand(15.5, 4.5);
        w.set("tile.rplamp.white", LAMP[0], Y, LAMP[2]);
        w.set(WIRE, LAMP[0] + 1, Y, LAMP[2]);
        w.set("69:0", LEVER[0], Y, LEVER[2]);
        lamp(w, LAMP, LEVER, true);
        w.stand(11.5, LATCH_Z + 0.5);
        w.h.then(() -> w.h.act(Workshop.BUILDER, "aim " + (LATCH[0] + 0.5) + " 100 " + (LATCH_Z + 0.5)));
        w.h.rest(3);
        w.set("tile.irtoggle", LATCH[0], Y, LATCH_Z);
        w.set("69:0", BUTTON[0], Y, LATCH_Z);
        w.set("tile.rplamp.white", SHOWS[0], Y, LATCH_Z);
        latch(w);
    }

    @Override
    public void again(Workshop w) {
        w.stand(15.5, 4.5);
        w.h.then(() -> {
            for (int[] at : new int[][] {LAMP, LEVER, LATCH, SHOWS}) {
                w.seen(at[0], at[1], at[2]);
            }
        });
        lamp(w, LAMP, LEVER, true);
        w.stand(11.5, LATCH_Z + 0.5);
        latch(w);
    }

    /** The latch turns by a hand too, whatever side its inputs are on. */
    private static void latch(Workshop w) {
        w.h.then(() -> w.h.act(Workshop.BUILDER, "aim " + (LATCH[0] + 0.5) + " 100 " + (LATCH_Z + 0.5))); // the mod follows the look
        w.h.rest(3);
        lamp(w, LATCH, LATCH, false);
    }

    /** A turn of the switch changes the other block, for the host and for both players. */
    private static void lamp(Workshop w, int[] shows, int[] by, boolean number) {
        String[] was = {null};
        w.h.then(() -> was[0] = state(w, shows, number));
        w.flip(by);
        w.h.rest(12);
        w.h.then(() -> {
            String is = state(w, shows, number);
            if (is.equals(was[0])) {
                w.h.fail("the block at " + shows[0] + " " + shows[2] + " stays " + is + " as " + by[0] + " " + by[2] + " is turned");
            } else {
                w.h.ok("betaredpower: the turn at " + by[0] + " " + by[2] + " made " + was[0] + " into " + is);
            }
            w.seen(shows[0], shows[1], shows[2]);
            w.seen(LATCH[0], LATCH[1], LATCH[2]);
        });
    }

    private static String state(Workshop w, int[] at, boolean number) {
        String out = w.h.world().getBlock(at[0], at[1], at[2]) + ":" + w.h.world().getBlockMetadata(at[0], at[1], at[2]);
        net.minecraft.block.entity.BlockEntity entity = w.h.world().getBlockEntity(at[0], at[1], at[2]);
        if (number || entity == null) {
            return out;
        }
        net.minecraft.nbt.NbtCompound data = new net.minecraft.nbt.NbtCompound();
        entity.writeNbt(data);
        StringBuilder all = new StringBuilder(out);
        for (Object each : data.getValues()) {
            all.append(' ').append(((net.minecraft.nbt.NbtElement) each).getName()).append('=').append(each);
        }
        return all.toString();
    }
}
