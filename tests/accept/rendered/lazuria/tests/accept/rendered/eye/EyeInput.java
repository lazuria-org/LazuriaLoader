package lazuria.tests.accept.rendered.eye;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.util.ArrayDeque;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.Display;

/**
 * The hand on the mouse and keyboard: what LWJGL's window would read from the display server. Positions are
 * pixels from the window's top left, as a player sees them; LWJGL counts y from the bottom.
 */
public final class EyeInput {
    private static final ArrayDeque<long[]> MOUSE = new ArrayDeque<>();
    private static final ArrayDeque<long[]> KEYS = new ArrayDeque<>();
    private static final boolean[] BUTTONS = new boolean[8];
    private static final boolean[] DOWN = new boolean[256];
    private static int x = 427;
    private static int y = 240;
    private static int turnX;
    private static int turnY;
    private static int wheel;

    private EyeInput() {
    }

    static int x() {
        return x;
    }

    static int y() {
        return y;
    }

    static synchronized void move(int toX, int toY) {
        x = toX;
        y = toY;
        event(-1, false, 0);
    }

    /** Moves a grabbed mouse: the view turns. */
    static synchronized void turn(int dx, int dy) {
        turnX += dx;
        turnY -= dy;
        MOUSE.add(new long[] {-1, 0, dx, -dy, 0, System.nanoTime()});
    }

    static synchronized void button(int button, boolean down) {
        BUTTONS[button] = down;
        event(button, down, 0);
    }

    static synchronized void wheel(int notches) {
        wheel += notches * 120;
        event(-1, false, notches * 120);
    }

    static synchronized void key(int key, char typed, boolean down) {
        DOWN[key] = down;
        KEYS.add(new long[] {key, down ? 1 : 0, down ? typed : 0, System.nanoTime()});
    }

    private static void event(int button, boolean down, int notches) {
        boolean grabbed = Mouse.isGrabbed();
        MOUSE.add(new long[] {button, down ? 1 : 0, grabbed ? 0 : x, grabbed ? 0 : bottom(), notches,
                System.nanoTime()});
    }

    private static int bottom() {
        return Display.getHeight() - 1 - y;
    }

    public static synchronized void pollMouse(IntBuffer at, ByteBuffer buttons) {
        boolean grabbed = Mouse.isGrabbed();
        at.put(0, grabbed ? turnX : x).put(1, grabbed ? turnY : bottom()).put(2, wheel);
        turnX = 0;
        turnY = 0;
        wheel = 0;
        for (int i = 0; i < BUTTONS.length && i < buttons.capacity(); i++) {
            buttons.put(buttons.position() + i, (byte) (BUTTONS[i] ? 1 : 0));
        }
    }

    public static synchronized void readMouse(ByteBuffer out) {
        while (!MOUSE.isEmpty() && out.remaining() >= Mouse.EVENT_SIZE) {
            long[] e = MOUSE.poll();
            out.put((byte) e[0]).put((byte) e[1]).putInt((int) e[2]).putInt((int) e[3]).putInt((int) e[4])
                    .putLong(e[5]);
        }
    }

    public static synchronized void pollKeyboard(ByteBuffer down) {
        for (int i = 0; i < DOWN.length && i < down.capacity(); i++) {
            down.put(down.position() + i, (byte) (DOWN[i] ? 1 : 0));
        }
    }

    public static synchronized void readKeyboard(ByteBuffer out) {
        while (!KEYS.isEmpty() && out.remaining() >= Keyboard.EVENT_SIZE) {
            long[] e = KEYS.poll();
            out.putInt((int) e[0]).put((byte) e[1]).putInt((int) e[2]).putLong(e[3]).put((byte) 0);
        }
    }

    public static synchronized void setCursorPosition(int toX, int toY) {
        x = toX;
        y = Display.getHeight() - 1 - toY;
    }

    public static boolean isActive() {
        return true;
    }

    public static boolean isVisible() {
        return true;
    }
}
