package lazuria.multiplayer;

import lazuria.multiplayer.rules.MoveChecks;

/** What a host takes from a guest whose client does not tell the truth, without a game. */
public final class GuestLimitTests {
    private GuestLimitTests() {
    }

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new AssertionError(what);
        }
    }

    /** The game takes whole turns off a look one by one: a look no turn can be taken off held the host's tick for good. */
    public static void testALookIsOneWholeTurnsCanBeTakenOff() {
        check(MoveChecks.looked(-725.5f) == -725.5f && MoveChecks.looked(36000.0f) == 36000.0f,
                "a player that turned round and round keeps its look to the bit");
        for (float wide : new float[] {1.0e30f, -1.0e30f, Float.MAX_VALUE, Float.NaN, Float.POSITIVE_INFINITY,
            Float.NEGATIVE_INFINITY}) {
            float look = MoveChecks.looked(wide);
            check(Math.abs(look) < 360.0f && look - 360.0f != look, "a look of " + wide + " is taken as " + look);
        }
    }

    public static void testARidersPushIsNoFurtherThanAMove() {
        check(MoveChecks.pushed(0.12) == 0.12 && MoveChecks.pushed(-9.5) == -9.5, "a rider steers as before");
        check(MoveChecks.pushed(1.0e300) == 0.0 && MoveChecks.pushed(Double.NaN) == 0.0
                && MoveChecks.pushed(Double.NEGATIVE_INFINITY) == 0.0, "a push no player has moves no vehicle");
    }
}
