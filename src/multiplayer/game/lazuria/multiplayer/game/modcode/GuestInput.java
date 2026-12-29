package lazuria.multiplayer.game.modcode;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import lazuria.multiplayer.game.guest.GuestPlayer;
import lazuria.multiplayer.game.menus.HostScreens;
import lazuria.multiplayer.game.server.Host;
import lazuria.multiplayer.modcode.PlayerTicks;
import lazuria.multiplayer.rules.HeldKeys;

/**
 * Input for mod code ({@code Keyboard.isKeyDown}, {@code Mouse.isButtonDown} and {@code Mouse.getDWheel} calls are
 * rewritten to these): the host's keys and mouse while the host's own pass of a tick hook runs, none in a guest's; in
 * what a guest does, the shift, control and alt keys that guest holds (rule {@code guest.held-keys}) and the wheel it
 * turned in its screen.
 */
public final class GuestInput {
    private static final MethodHandle KEY = input("org.lwjgl.input.Keyboard", "isKeyDown",
            MethodType.methodType(boolean.class, int.class));
    private static final MethodHandle BUTTON = input("org.lwjgl.input.Mouse", "isButtonDown",
            MethodType.methodType(boolean.class, int.class));
    private static final MethodHandle WHEEL = input("org.lwjgl.input.Mouse", "getDWheel",
            MethodType.methodType(int.class));

    private GuestInput() {
    }

    private static MethodHandle input(String owner, String name, MethodType type) {
        try {
            return MethodHandles.publicLookup().findStatic(Class.forName(owner, false, GuestInput.class.getClassLoader()),
                    name, type);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("LWJGL input is missing: " + error, error);
        }
    }

    /** A ridden vehicle can tick in the world long after the guest's move ended. */
    public static boolean riderKey(int key, Object passenger) throws Throwable {
        if (passenger instanceof GuestPlayer) {
            return !PlayerTicks.guestPass() && HeldKeys.down(((GuestPlayer) passenger).guest.heldKeys, key);
        }
        return keyDown(key);
    }

    public static boolean keyDown(int key) throws Throwable {
        if (PlayerTicks.guestPass()) {
            return false;
        }
        GuestPlayer acting = acting();
        return acting != null ? HeldKeys.down(acting.guest.heldKeys, key) : pressed(key);
    }

    /** Whether this game's own player holds the key. */
    public static boolean pressed(int key) {
        try {
            return (boolean) KEY.invokeExact(key);
        } catch (Throwable error) {
            throw new IllegalStateException("LWJGL's keyboard failed: " + error, error);
        }
    }

    private static GuestPlayer acting() {
        return Host.running == null ? null : Host.running.context;
    }

    public static boolean buttonDown(int button) throws Throwable {
        return HeldKeys.localMouse(PlayerTicks.guestPass(), acting() != null) && (boolean) BUTTON.invokeExact(button);
    }

    /** How far the wheel turned since it was last asked. */
    public static int wheel() throws Throwable {
        if (PlayerTicks.guestPass() || acting() != null) {
            return HostScreens.takeWheel();
        }
        int turned = (int) WHEEL.invokeExact();
        if (turned != 0) {
            HostScreens.wheeled(turned);
        }
        return turned;
    }
}
