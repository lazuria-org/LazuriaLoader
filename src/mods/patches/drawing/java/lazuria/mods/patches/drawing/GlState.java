package lazuria.mods.patches.drawing;

import java.lang.reflect.Method;

/**
 * How OpenGL stands before something is drawn, and put back after it threw half way: the matrices it had pushed are
 * popped, and the switches it had turned are turned back. Asking OpenGL can hold a frame up, so it is asked seldom:
 * the answer is the same for all that is drawn in a frame at one depth.
 */
final class GlState {
    private static final int MODELVIEW = 0x1700;
    private static final int MODELVIEW_DEPTH = 0x0BA3;
    private static final int DEPTH_WRITES = 0x0B72;
    /** Pictures, light, blending, back faces, see-through corners, depth and the length of a face's direction. */
    private static final int[] SWITCHES = {0x0DE1, 0x0B50, 0x0BE2, 0x0B44, 0x0BC0, 0x0B71, 0x803A};
    private final Class<?> gl;
    private int depth;
    private boolean writes;
    private final boolean[] on = new boolean[SWITCHES.length];

    /** Of the class with OpenGL's calls; null where there is none, which leaves all as it stands. */
    GlState(Class<?> gl) {
        this.gl = gl;
    }

    void take() {
        try {
            if (gl != null) {
                depth = (Integer) call("glGetInteger", MODELVIEW_DEPTH);
                writes = (Boolean) call("glGetBoolean", DEPTH_WRITES);
                for (int i = 0; i < SWITCHES.length; i++) {
                    on[i] = (Boolean) call("glIsEnabled", SWITCHES[i]);
                }
            }
        } catch (ReflectiveOperationException | RuntimeException unread) {
            depth = 0;
        }
    }

    void restore() {
        if (depth <= 0) {
            return; // nothing was read
        }
        try {
            call("glMatrixMode", MODELVIEW);
            for (int more = (Integer) call("glGetInteger", MODELVIEW_DEPTH) - depth; more > 0; more--) {
                gl.getMethod("glPopMatrix").invoke(null);
            }
            Method mask = gl.getMethod("glDepthMask", boolean.class);
            mask.invoke(null, writes);
            for (int i = 0; i < SWITCHES.length; i++) {
                call(on[i] ? "glEnable" : "glDisable", SWITCHES[i]);
            }
        } catch (ReflectiveOperationException | RuntimeException unwritten) {
            // drawn on as it stands
        }
    }

    private Object call(String name, int value) throws ReflectiveOperationException {
        return gl.getMethod(name, int.class).invoke(null, value);
    }
}
