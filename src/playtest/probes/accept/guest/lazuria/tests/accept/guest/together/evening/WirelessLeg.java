package lazuria.tests.accept.guest.together.evening;

import net.minecraft.block.entity.BlockEntity;

/**
 * A transmitter beside a lever and a receiver beside redstone dust, on the frequency they come with; then the builder sets
 * the first and the other player the second to the next one in their screens, and the dust follows on the same alone. A
 * clocker on that frequency beats the dust, and a remote in the hand lights it.
 */
final class WirelessLeg implements Leg {
    private static final int Y = Workshop.Y;
    private static final int[] SENDER = {-18, Y, 4};
    private static final int[] SWITCH = {-19, Y, 4};
    private static final int[] RECEIVER = {-18, Y, 8};
    private static final int[] DUST = {-17, Y, 8};
    private static final int[] CLOCKER = {-20, Y, 7};
    private static final int[] RUNS = {-20, Y, 6};
    /** Samples, two ticks each: the clocker goes by the clock on the wall, once a second. */
    private static final int SAMPLES = 400;
    /** The button for the next frequency, and the remote's own, which starts and ends its sending. */
    private static final int NEXT = 0;
    private static final int SEND = 8;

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
        tune(w, Workshop.BUILDER, SENDER, "GuiRedstoneWirelessT");
        w.h.then(() -> check(w, false, "its sender alone set to the next frequency"));
        tune(w, Workshop.OTHER, RECEIVER, "GuiRedstoneWirelessR");
        w.h.then(() -> check(w, true, "set to its sender's frequency by the other player"));
        turn(w, false);
        remote(w);
        w.make("tile.clocker", 1);
        w.make("69:0", 1);
        w.stand(-16.5, 5.5);
        w.set("tile.clocker", CLOCKER[0], Y, CLOCKER[2]);
        w.set("69:0", RUNS[0], Y, RUNS[2]);
        w.flip(RUNS); // it beats while it has power
        beats(w, false);
        tune(w, Workshop.OTHER, CLOCKER, "GuiRedstoneWirelessClocker");
        beats(w, true);
    }

    @Override
    public void again(Workshop w) {
        w.stand(-16.5, 5.5);
        beats(w, true);
        w.h.then(() -> w.h.ok("wireless: the sender is on frequency " + frequency(w, SENDER) + ", the receiver on "
                + frequency(w, RECEIVER) + ", the clocker on " + frequency(w, CLOCKER)));
    }

    /** That player opens it and presses for the next frequency. */
    private static void tune(Workshop w, int guest, int[] at, String screen) {
        String[] before = new String[1];
        w.h.then(() -> {
            before[0] = frequency(w, at);
            w.open(guest, at);
        });
        w.h.rest(3);
        w.h.then(() -> {
            String shown = w.h.act(guest, "why");
            if (!shown.contains(screen)) {
                w.h.fail("guest " + guest + " has no " + screen + " open but " + shown);
            }
            w.h.act(guest, "button " + NEXT);
        });
        w.h.rest(3);
        w.h.then(() -> w.h.act(guest, "close"));
        w.h.rest(8);
        w.h.then(() -> {
            String now = frequency(w, at);
            if (now.equals(before[0])) {
                w.h.fail("guest " + guest + "'s press in " + screen + " left the frequency at " + now);
            }
        });
    }

    private static String frequency(Workshop w, int[] at) {
        BlockEntity entity = w.h.world().getBlockEntity(at[0], at[1], at[2]);
        try {
            return String.valueOf(entity.getClass().getMethod("getFreq").invoke(entity));
        } catch (ReflectiveOperationException none) {
            throw new IllegalStateException(none);
        }
    }

    /** A remote made, tuned and pressed in the hand. */
    private static void remote(Workshop w) {
        w.make("item.remote", 1);
        w.stand(-16.5, 5.5);
        w.h.then(() -> w.hold(w.thing("item.remote")));
        w.h.rest(3);
        w.h.then(() -> w.h.act(Workshop.BUILDER, "useitem"));
        w.h.rest(5);
        w.h.then(() -> {
            String shown = w.h.act(Workshop.BUILDER, "why");
            if (!shown.contains("GuiRedstoneWirelessRemote")) {
                w.h.fail("the remote opens " + shown);
            }
            w.h.act(Workshop.BUILDER, "button " + NEXT);
            w.h.act(Workshop.BUILDER, "button " + SEND);
        });
        w.h.rest(3);
        w.h.then(() -> w.h.act(Workshop.BUILDER, "close"));
        int[] lit = {0};
        for (int i = 0; i < 40; i++) {
            w.h.then(() -> lit[0] += power(w) > 0 ? 1 : 0);
            w.h.rest(1);
        }
        w.h.then(() -> {
            if (lit[0] > 0) {
                w.h.ok("wireless: the remote lit the dust for " + lit[0] + " of 40 ticks");
            } else {
                w.h.fail("the remote never lit the dust");
            }
        });
    }

    /** Whether the dust goes on and off by itself. */
    private static void beats(Workshop w, boolean should) {
        int[] turns = {0, -1};
        for (int i = 0; i < SAMPLES; i++) {
            w.h.then(() -> {
                int now = power(w) > 0 ? 1 : 0;
                turns[0] += turns[1] >= 0 && turns[1] != now ? 1 : 0;
                turns[1] = now;
            });
            w.h.rest(2);
        }
        w.h.then(() -> {
            if (turns[0] > 1 == should) {
                w.h.ok("wireless: the dust turned " + turns[0] + " times in " + 2 * SAMPLES + " ticks, the clocker on " + frequency(w, CLOCKER));
            } else {
                w.h.fail("the dust turned " + turns[0] + " times in " + 2 * SAMPLES + " ticks with the clocker on " + frequency(w, CLOCKER)
                        + " and the receiver on " + frequency(w, RECEIVER));
            }
        });
    }

    private static void turn(Workshop w, boolean on) {
        w.flip(SWITCH);
        w.h.rest(10);
        w.h.then(() -> check(w, on, "its sender turned " + (on ? "on" : "off")));
    }

    private static int power(Workshop w) {
        return w.h.world().getBlockMetadata(DUST[0], Y, DUST[2]);
    }

    private static void check(Workshop w, boolean on, String when) {
        int power = power(w);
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
