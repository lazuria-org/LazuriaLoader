package org.lwjgl.input;

import java.nio.IntBuffer;
import org.lwjgl.LWJGLException;

/**
 * Cursor stand-in: the game's mouse helper makes an empty cursor to hide the pointer. It holds nothing; LWJGL's
 * own cursor asks the native display for its capabilities as it is made, which a client with no window has not.
 */
public final class Cursor {
    public static final int CURSOR_ONE_BIT_TRANSPARENCY = 1;
    public static final int CURSOR_8_BIT_ALPHA = 2;
    public static final int CURSOR_ANIMATION = 4;

    public Cursor(int width, int height, int x, int y, int images, IntBuffer pixels, IntBuffer delays)
            throws LWJGLException {
    }

    public static int getMinCursorSize() {
        return 1;
    }

    public static int getMaxCursorSize() {
        return 64;
    }

    public static int getCapabilities() {
        return 0;
    }

    public void destroy() {
    }
}
