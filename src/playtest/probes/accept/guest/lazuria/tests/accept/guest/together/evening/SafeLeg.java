package lazuria.tests.accept.guest.together.evening;

/** Beta IC2's personal safe: it opens for the builder alone, before and after the host's start. */
final class SafeLeg implements Leg {
    private static final int Y = Workshop.Y;
    private static final int[] SAFE = {-6, Y, 9};
    private static final String IRON = "265:0";

    @Override
    public String name() {
        return "safe";
    }

    @Override
    public String needs() {
        return "ic2.TileEntityTradeOMat";
    }

    @Override
    public void build(Workshop w) {
        w.make("blockPersonalChest", 1);
        w.stand(-5.5, 7.5);
        w.set("blockPersonalChest", SAFE[0], Y, SAFE[2]);
        w.fill(SAFE, 0, IRON, 20);
        safe(w);
    }

    @Override
    public void again(Workshop w) {
        w.stand(-5.5, 7.5);
        safe(w);
    }

    private static void safe(Workshop w) {
        w.h.rest(20); // a block entity's save data, the owner's name with it, goes out every ten ticks
        w.h.then(() -> {
            w.h.act(Workshop.OTHER, "close");
            w.h.use(Workshop.OTHER, SAFE[0], SAFE[1], SAFE[2], 1);
            w.h.act(Workshop.OTHER, "declare");
            boolean opens = w.h.player(Workshop.OTHER).menu != w.h.player(Workshop.OTHER).playerMenu;
            String screen = w.h.act(Workshop.OTHER, "screen");
            if (opens || !screen.isEmpty()) {
                w.h.fail("the builder's safe opens for the other player: " + opens + " " + screen);
            } else {
                w.h.ok("safe: the builder's safe stays shut for the other player");
            }
            w.h.act(Workshop.OTHER, "close");
            w.open(Workshop.BUILDER, SAFE);
            int holds = w.holds(SAFE, IRON);
            if (holds == 20) {
                w.h.ok("safe: the builder finds the 20 iron in its safe");
            } else {
                w.h.fail("the safe holds " + holds + " of 20 iron");
            }
            w.same("with the safe open");
            w.h.act(Workshop.BUILDER, "close");
        });
        w.h.rest(3);
    }
}
