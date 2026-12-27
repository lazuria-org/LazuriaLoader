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

    /** 1.2.5's {@code StringTranslate.getCurrentLanguage()}: Beta has en_US only. */
    public static String languageCode(net.minecraft.locale.Language language) {
        return "en_US";
    }

    /** The font and place of the 1.2.5 text field being built ({@code Ctors}), until Beta's constructor takes them. */
    private static final ThreadLocal<Object[]> FIELD = new ThreadLocal<>();

    public static void fieldTaking(TextRenderer font, int x, int y, int width, int height) {
        FIELD.set(new Object[] {font, x, y, width, height});
    }

    public static TextRenderer fieldFont() {
        return (TextRenderer) FIELD.get()[0];
    }

    public static int fieldPlace(int which) {
        return (Integer) FIELD.get()[which + 1];
    }

    /** 1.2.5's {@code GuiTextField.isFocused()}: Beta's field's focus. */
    public static boolean fieldFocused(net.minecraft.client.gui.widget.TextFieldWidget field) {
        return field.focused;
    }

    /**
     * 1.2.5's {@code GuiTextField.textboxKeyTyped(char, key)}: Beta's field takes the key while focused and
     * editable, and the answer is whether it took it. A tab is not typed, as 1.2.5's field takes none (Beta's
     * moves to its screen's next field, and a 1.2.5 field has no screen).
     */
    public static boolean fieldKey(net.minecraft.client.gui.widget.TextFieldWidget field, char typed, int key) {
        if (typed == '\t') {
            return false;
        }
        boolean takes = field.focused && field.editable;
        field.keyPressed(typed, key);
        return takes;
    }

    /**
     * 1.2.5's {@code KeyBinding.pressed}: whether the binding's key (or mouse button, below 0) is down now. 1.2.5
     * keeps it from the key events it reads; Beta reads none for a binding, so the bridge asks the keyboard.
     */
    public static boolean keyPressed(net.minecraft.client.options.KeyBinding binding) {
        if (binding.keyCode < 0) {
            return org.lwjgl.input.Mouse.isCreated() && org.lwjgl.input.Mouse.isButtonDown(binding.keyCode + 100);
        }
        return org.lwjgl.input.Keyboard.isCreated() && org.lwjgl.input.Keyboard.isKeyDown(binding.keyCode);
    }

    /** Where a mod's menu screen set its background to start ({left, top}), kept per screen. */
    private static final java.util.Map<Object, int[]> CORNERS = new java.util.WeakHashMap<>();

    /**
     * 1.2.5's {@code GuiContainer.guiLeft} and {@code guiTop}: where a menu screen's background starts, as the screen
     * last set it, else centred as Beta draws it.
     */
    public static synchronized int left(net.minecraft.client.gui.screen.inventory.menu.InventoryMenuScreen screen) {
        int[] set = CORNERS.get(screen);
        return set != null && set[0] != Integer.MIN_VALUE ? set[0]
                : (screen.width - (Integer) lazuli.loader.hooks.b173.Access.menu_screen_width(screen)) / 2;
    }

    public static synchronized int top(net.minecraft.client.gui.screen.inventory.menu.InventoryMenuScreen screen) {
        int[] set = CORNERS.get(screen);
        return set != null && set[1] != Integer.MIN_VALUE ? set[1]
                : (screen.height - (Integer) lazuli.loader.hooks.b173.Access.menu_screen_height(screen)) / 2;
    }

    public static synchronized void left(net.minecraft.client.gui.screen.inventory.menu.InventoryMenuScreen screen,
            int left) {
        CORNERS.computeIfAbsent(screen, s -> new int[] {Integer.MIN_VALUE, Integer.MIN_VALUE})[0] = left;
    }

    public static synchronized void top(net.minecraft.client.gui.screen.inventory.menu.InventoryMenuScreen screen,
            int top) {
        CORNERS.computeIfAbsent(screen, s -> new int[] {Integer.MIN_VALUE, Integer.MIN_VALUE})[1] = top;
    }

    /** 1.2.5's {@code GuiContainer.itemRenderer}, which a mod's menu screen reads; private on Beta. */
    public static ItemRenderer itemRenderer() {
        return (ItemRenderer) lazuli.loader.hooks.b173.Access.menu_screen_item_renderer(null);
    }

    /** A mod's screen sets {@code GuiContainer.itemRenderer}, one field for each menu screen (Extra Bees' dictionary). */
    public static void itemRenderer(ItemRenderer renderer) {
        lazuli.loader.hooks.b173.Access.menu_screen_item_renderer_set(null, renderer);
    }

    /** 1.2.5's {@code Slot.inventory}, which a mod's slot reads; private on Beta. */
    public static net.minecraft.inventory.Inventory inventory(net.minecraft.inventory.slot.InventorySlot slot) {
        return (net.minecraft.inventory.Inventory) lazuli.loader.hooks.b173.Access.slot_inventory(slot);
    }

    public static void mouse(int mouseX, int mouseY) {
        x = mouseX;
        y = mouseY;
    }

    /**
     * A 1.2.5 menu screen's own call of {@code drawGuiContainerBackgroundLayer(partial, x, y)}: Beta's
     * {@code renderMenuBackground}, which the bridge gives the mod class, with that mouse position.
     */
    public static void drawBackground(net.minecraft.client.gui.screen.inventory.menu.InventoryMenuScreen screen,
            float partial, int mouseX, int mouseY) {
        int ownX = x;
        int ownY = y;
        mouse(mouseX, mouseY);
        try {
            screen.renderMenuBackground(partial);
        } finally {
            mouse(ownX, ownY);
        }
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
