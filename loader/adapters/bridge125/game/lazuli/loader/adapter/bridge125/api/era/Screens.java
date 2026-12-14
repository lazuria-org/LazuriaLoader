package lazuli.loader.adapter.bridge125.api.era;

import net.minecraft.client.render.TextRenderer;
import net.minecraft.client.render.entity.ItemRenderer;
import net.minecraft.client.render.platform.Lighting;
import org.lwjgl.opengl.GL11;

/**
 * 1.2.5's screen drawing members Beta lacks, and the mouse position Beta's menu screen draws with:
 * Beta's {@code InventoryMenuScreen.render} records it while 1.2.5 mods are installed, for a 1.2.5
 * menu screen's background method, which takes it.
 */
public final class Screens {
    private static int x;
    private static int y;

    private Screens() {
    }

    /**
     * 1.2.5's {@code GuiContainer.guiLeft} and {@code guiTop}: where a menu screen's background starts,
     * centred as Beta draws it.
     */
    public static int left(net.minecraft.client.gui.screen.inventory.menu.InventoryMenuScreen screen) {
        return (screen.width - (Integer) lazuli.loader.hooks.b173.Access.menu_screen_width(screen)) / 2;
    }

    public static int top(net.minecraft.client.gui.screen.inventory.menu.InventoryMenuScreen screen) {
        return (screen.height - (Integer) lazuli.loader.hooks.b173.Access.menu_screen_height(screen)) / 2;
    }

    /** 1.2.5's {@code GuiContainer.itemRenderer}, which a mod's menu screen reads; private on Beta. */
    public static ItemRenderer itemRenderer() {
        return (ItemRenderer) lazuli.loader.hooks.b173.Access.menu_screen_item_renderer(null);
    }

    /** 1.2.5's {@code Slot.inventory}, which a mod's slot reads; private on Beta. */
    public static net.minecraft.inventory.Inventory inventory(net.minecraft.inventory.slot.InventorySlot slot) {
        return (net.minecraft.inventory.Inventory) lazuli.loader.hooks.b173.Access.slot_inventory(slot);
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

    /** 1.2.5's {@code drawStringWithShadow}, which answers where the drawn text ends; Beta's answers nothing. */
    public static int drawWithShadow(TextRenderer text, String line, int x, int y, int color) {
        text.drawWithShadow(line, x, y, color);
        return line == null ? x : x + 1 + text.getWidth(line);
    }

    /**
     * 1.2.5's {@code enableGUIStandardItemLighting}: Beta's item lighting with its two lights turned
     * to face a flat screen (a quarter turn less about the vertical, tipped toward the viewer).
     */
    public static void turnOnGui() {
        GL11.glPushMatrix();
        GL11.glRotatef(-30, 0, 1, 0);
        GL11.glRotatef(165, 1, 0, 0);
        Lighting.turnOn();
        GL11.glPopMatrix();
    }

    /**
     * 1.2.5's {@code RenderItem.zLevel}, kept per renderer: Beta's item renderer draws menu items at
     * the screen's own depth, so the value draws nothing differently.
     */
    public static float zOffset(ItemRenderer renderer) {
        Float z = Z.get(renderer);
        return z == null ? 0 : z;
    }

    public static void zOffset(ItemRenderer renderer, float z) {
        Z.put(renderer, z);
    }

    private static final java.util.Map<ItemRenderer, Float> Z = new java.util.WeakHashMap<>();
}
