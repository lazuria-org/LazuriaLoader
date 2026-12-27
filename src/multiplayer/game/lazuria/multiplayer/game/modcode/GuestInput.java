package lazuria.multiplayer.game.modcode;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import lazuria.multiplayer.modcode.PlayerTicks;

/**
 * Input for mod code ({@code Keyboard.isKeyDown}, {@code Mouse.isButtonDown} calls are rewritten to
 * these): the host's keys and mouse while the host's own pass of a tick hook runs, none in a guest's.
 */
public final class GuestInput {
    private static final MethodHandle KEY = input("org.lwjgl.input.Keyboard", "isKeyDown");
    private static final MethodHandle BUTTON = input("org.lwjgl.input.Mouse", "isButtonDown");

    private GuestInput() {
    }

    private static MethodHandle input(String owner, String name) {
        try {
            return MethodHandles.publicLookup().findStatic(Class.forName(owner, false, GuestInput.class.getClassLoader()),
                    name, MethodType.methodType(boolean.class, int.class));
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("LWJGL input is missing: " + error, error);
        }
    }

    public static boolean keyDown(int key) throws Throwable {
        return !PlayerTicks.guestPass() && (boolean) KEY.invokeExact(key);
    }

    public static boolean buttonDown(int button) throws Throwable {
        return !PlayerTicks.guestPass() && (boolean) BUTTON.invokeExact(button);
    }
}
