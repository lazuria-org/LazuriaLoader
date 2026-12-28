package lazuria.tests.accept.guest.together.evening;

/** A transmitter beside a lever and a receiver beside redstone dust, both on the frequency they come with. */
final class WirelessLeg implements Leg {
    private static final int Y = Workshop.Y;
    private static final int[] SENDER = {-18, Y, 4};
    private static final int[] SWITCH = {-19, Y, 4};
    private static final int[] RECEIVER = {-18, Y, 8};
    private static final int[] DUST = {-17, Y, 8};

    @Override
    public String name() {
        return "wireless";
    }

    @Override
    public void build(Workshop w) {
        w.make("tile.wifit", 1);
        w.make("tile.wifir", 1);
        w.make("69:0", 1);
        w.stand(-16.5, 5.5);
        w.set("tile.wifit", SENDER[0], Y, SENDER[2]);
        w.set("69:0", SWITCH[0], Y, SWITCH[2]);
        w.set("tile.wifir", RECEIVER[0], Y, RECEIVER[2]);
        w.h.then(() -> w.have("331:0", 1));
        w.set("331:0", DUST[0], Y, DUST[2]);
        turn(w, true);
        turn(w, false);
        turn(w, true);
    }

    @Override
    public void again(Workshop w) {
        w.stand(-16.5, 5.5);
        w.h.then(() -> check(w, true, "as the host started"));
        turn(w, false);
        turn(w, true);
    }

    private static void turn(Workshop w, boolean on) {
        w.flip(SWITCH);
        w.h.rest(10);
        w.h.then(() -> check(w, on, "its sender turned " + (on ? "on" : "off")));
    }

    private static void check(Workshop w, boolean on, String when) {
        int power = w.h.world().getBlockMetadata(DUST[0], Y, DUST[2]);
        if (power > 0 == on) {
            w.h.ok("wireless: the dust beside the receiver has power " + power + ", " + when);
        } else {
            w.h.fail("the dust beside the wireless receiver has power " + power + ", " + when);
        }
        w.seen(DUST[0], Y, DUST[2]);
        w.seen(RECEIVER[0], Y, RECEIVER[2]);
        w.seen(SENDER[0], Y, SENDER[2]);
    }
}
