package org.lwjgl.opengl;

/**
 * Window stand-in for a client with no window (the dedicated host): the calls Minecraft.startGame
 * makes (display mode, parent, create) and the frame loop's. Nothing is created on screen; the
 * display reports itself created once startGame created it, and stays active (focused). Its update
 * is the input poll, as LWJGL's is (the {@code worldline*} input methods are for test drivers).
 */
public final class Display {
    private static String title = "Minecraft";
    private static boolean created;
    private static DisplayMode mode = new DisplayMode(854, 480);

    private Display() {}

    public static boolean isCreated() { return created; }
    public static boolean isActive() { return true; }
    public static boolean isVisible() { return true; }
    public static boolean isCloseRequested() { return false; }
    public static boolean isDirty() { return false; }
    public static int getWidth() { return mode.getWidth(); }
    public static int getHeight() { return mode.getHeight(); }
    public static String getTitle() { return title; }
    public static void setTitle(String newTitle) { title = newTitle != null ? newTitle : ""; }
    public static void swapBuffers() {}
    public static void destroy() { created = false; }
    public static void update() { org.lwjgl.input.Mouse.worldlinePoll(); }
    public static void update(boolean processMessages) { update(); }
    public static void processMessages() {}
    public static void sync(int fps) {}
    public static void create() { created = true; }
    public static void create(PixelFormat format) { created = true; }
    public static void setDisplayMode(DisplayMode newMode) { mode = newMode; }
    public static DisplayMode getDisplayMode() { return mode; }
    public static DisplayMode getDesktopDisplayMode() { return new DisplayMode(1920, 1080); }
    public static DisplayMode[] getAvailableDisplayModes() { return new DisplayMode[] {mode}; }
    public static void setFullscreen(boolean fullscreen) {}
    public static boolean isFullscreen() { return false; }
    public static void setParent(java.awt.Canvas parent) {}
    public static void setVSyncEnabled(boolean sync) {}
    public static void setResizable(boolean resizable) {}
    public static boolean wasResized() { return false; }
    public static void makeCurrent() {}
    public static void releaseContext() {}
    public static void setIcon(java.nio.ByteBuffer[] icons) {}
    public static String getAdapter() { return "headless"; }
    public static String getVersion() { return "0"; }
}
