package lazuria.multiplayer.modcode;

import lazuria.multiplayer.rules.HeldKeys;

public final class GuestButtonTests {
    public static void testAButtonIsLocalOnlyOutsideGuestCode() {
        if (!HeldKeys.localMouse(false, false) || HeldKeys.localMouse(true, false)
                || HeldKeys.localMouse(false, true) || HeldKeys.localMouse(true, true)) {
            throw new AssertionError("a host mouse button reached a guest");
        }
    }
}
