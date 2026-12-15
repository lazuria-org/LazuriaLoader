package org.lwjgl.input;

/** Game controller stand-in: none attached. */
public final class Controllers {
    private Controllers() {}

    public static void create() {}
    public static boolean isCreated() { return true; }
    public static int getControllerCount() { return 0; }
    public static void poll() {}
    public static boolean next() { return false; }
    public static void clearEvents() {}
    public static void destroy() {}
}
