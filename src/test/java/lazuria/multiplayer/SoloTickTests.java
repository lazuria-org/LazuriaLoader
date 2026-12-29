package lazuria.multiplayer;

import java.util.ArrayList;
import java.util.List;
import lazuria.multiplayer.modcode.TickFaults;

/** A solo world has no second copy of the inventory to correct a replay. */
public final class SoloTickTests {
    private SoloTickTests() {
    }

    public static void testAFailedSoloTransferDoesNotStartAgain() {
        List<String> log = new ArrayList<>();
        TickFaults local = TickFaults.local(log::add, o -> false);
        Object broken = new Object();
        int[] slots = {2, 0};
        Runnable transfer = () -> {
            slots[0]--;
            slots[1]++;
            throw new IllegalStateException("no lamp");
        };
        for (long tick : new long[] {1, 2, 101, 10000}) {
            local.run(broken, () -> "conveyor", tick, transfer);
        }
        check(slots[0] == 1 && slots[1] == 1 && log.size() == 1, "one move, one failure");
        local.run(new Object(), () -> "new conveyor", 10001, () -> slots[1]++);
        check(slots[1] == 2, "the replacement runs");
        TickFaults.local(log::add, o -> false).run(broken, () -> "another world", 1, transfer);
        check(log.size() == 2 && log.get(1).contains("another world"), "fresh log in another world");
        try {
            local.run(new Object(), () -> "fatal", 5, () -> { throw new StackOverflowError(); });
            throw new AssertionError("hid a VM failure");
        } catch (StackOverflowError expected) {
            check(log.size() == 2, "no attempt to log a fatal error");
        }
    }

    private static void check(boolean ok, String why) {
        if (!ok) {
            throw new AssertionError(why);
        }
    }
}
