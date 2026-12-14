package lazuli.loader.adapter.bridge125.api.era;

/**
 * The mouse position Beta's menu screen draws with: Beta's {@code InventoryMenuScreen.render} records
 * it while 1.2.5 mods are installed, for a 1.2.5 menu screen's background method, which takes it.
 */
public final class Screens {
    private static int x;
    private static int y;

    private Screens() {
    }

    public static void mouse(int mouseX, int mouseY) {
        x = mouseX;
        y = mouseY;
    }

    public static int mouseX() {
        return x;
    }

    public static int mouseY() {
        return y;
    }
}
