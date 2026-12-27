package lazuria.multiplayer.game.modcode;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/** A guest's replay draws nothing on a host that draws: its colour and depth writes are off meanwhile. */
final class ReplayMask {
    private static MethodHandle colorMask;
    private static MethodHandle depthMask;
    private static boolean glMissing;

    private ReplayMask() {
    }

    /** Colour and depth writes off ({@code false}) or back on, on a host that draws. */
    static void mask(boolean draws, boolean on) {
        if (!draws || glMissing) {
            return;
        }
        try {
            if (colorMask == null) {
                Class<?> gl = Class.forName("org.lwjgl.opengl.GL11");
                colorMask = MethodHandles.publicLookup().findStatic(gl, "glColorMask", MethodType.methodType(void.class,
                        boolean.class, boolean.class, boolean.class, boolean.class));
                depthMask = MethodHandles.publicLookup().findStatic(gl, "glDepthMask",
                        MethodType.methodType(void.class, boolean.class));
            }
            colorMask.invoke(on, on, on, on);
            depthMask.invoke(on);
        } catch (Throwable error) {
            glMissing = true;
        }
    }
}
