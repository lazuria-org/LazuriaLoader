package lazuria.mods.patches.redpower;

import java.util.Arrays;

public final class CableTests {
    private CableTests() {
    }

    public static void testAnAbsentOrShortCableArrayLeavesOnlyMissingChannelsOff() {
        byte[] expected = new byte[16];
        if (!Arrays.equals(CablePatch.channels(new byte[0]), expected)) {
            throw new AssertionError("missing tag");
        }
        expected[0] = -1;
        expected[1] = 5;
        if (!Arrays.equals(CablePatch.channels(new byte[] {-1, 5}), expected)) {
            throw new AssertionError("lost a supplied channel");
        }
        if (CablePatch.channels(expected) != expected || CablePatch.channels(null) != null) {
            throw new AssertionError("changed a complete cable or the original null path");
        }
    }
}
