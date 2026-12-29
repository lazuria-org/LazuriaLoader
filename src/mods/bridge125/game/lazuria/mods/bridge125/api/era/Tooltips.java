package lazuria.mods.bridge125.api.era;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.render.TextRenderer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.locale.Language;
import org.lwjgl.opengl.GL11;

/**
 * A 1.2.5 item's tooltip on Beta's menu screens: its own name ({@code Item.getItemDisplayName}) and
 * the lines it adds below in grey ({@code Item.addInformation}). Beta's {@code InventoryMenuScreen}
 * draws one line, the translated name; while 1.2.5 mods are installed its three tooltip calls come
 * here (the loader's {@code CallSites}). A mod item's overrides keep the 1.2.5 methods' intermediary
 * names, which Beta's items do not have.
 */
public final class Tooltips {
    private static final Overrides NAME = new Overrides("m_73730785", ItemStack.class);
    private static final Overrides HOVER = new Overrides("m_82749793", ItemStack.class, List.class);
    private static final int LINE = 10;
    private static ItemStack hovered;

    private Tooltips() {
    }

    /** The hovered stack's translation key; the stack is kept for the name and lines that follow. */
    public static String key(ItemStack stack) {
        hovered = stack;
        return stack.getTranslationKey();
    }

    /** The tooltip's name: the hovered 1.2.5 item's own, else Beta's translation. */
    public static String name(Language language, String key) {
        ItemStack stack = hovered;
        return stack == null || stack.getItem() == null ? language.translateName(key)
                : displayName(stack.getItem(), stack);
    }

    /** The name line, then the hovered item's 1.2.5 lines on a background that grows to hold them. */
    public static void draw(TextRenderer text, String name, int x, int y, int color) {
        text.drawWithShadow(name, x, y, color);
        ItemStack stack = hovered;
        hovered = null;
        List<String> lines = new ArrayList<>();
        if (stack != null && stack.getItem() != null) {
            hoverText(stack.getItem(), stack, lines);
        }
        if (lines.isEmpty()) {
            return;
        }
        int nameWidth = text.getWidth(name);
        int width = nameWidth;
        for (String line : lines) {
            width = Math.max(width, text.getWidth(line));
        }
        int bottom = y + 13 + LINE * lines.size();
        fill(x - 3, y + 11, x + width + 3, bottom);
        if (width > nameWidth) {
            fill(x + nameWidth + 3, y - 3, x + width + 3, y + 11);
        }
        for (int i = 0; i < lines.size(); i++) {
            text.drawWithShadow("§7" + lines.get(i), x, y + 12 + LINE * i, -1);
        }
    }

    /** The translucent black of Beta's tooltip box. */
    private static void fill(int left, int top, int right, int bottom) {
        int textured = GL11.GL_TEXTURE_2D;
        GL11.glDisable(textured);
        GL11.glEnable(GL11.GL_BLEND);
        int source = GL11.GL_SRC_ALPHA;
        GL11.glBlendFunc(source, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glColor4f(0, 0, 0, 0xC0 / 255F);
        GL11.glBegin(GL11.GL_QUADS);
        GL11.glVertex2f(right, top);
        GL11.glVertex2f(left, top);
        GL11.glVertex2f(left, bottom);
        GL11.glVertex2f(right, bottom);
        GL11.glEnd();
        GL11.glColor4f(1, 1, 1, 1);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glEnable(textured);
    }

    /** 1.2.5's {@code Item.getItemDisplayName(stack)}: the item's override, else its translated name. */
    public static String displayName(Item item, ItemStack stack) {
        Method own = NAME.of(item);
        return own != null ? (String) Overrides.call(own, item, stack) : displayNameSuper(item, stack);
    }

    /** The name the stack's item gives it itself, for a list made for Beta's items; null when it leaves that to its key. */
    public static String ownName(ItemStack stack) {
        Method own = stack == null || stack.getItem() == null ? null : NAME.of(stack.getItem());
        return own == null ? null : (String) Overrides.call(own, stack.getItem(), stack);
    }

    public static String displayNameSuper(Item item, ItemStack stack) {
        String key = item.getTranslationKey(stack);
        return key == null ? "" : ("" + Language.getInstance().translateName(key)).trim();
    }

    /** 1.2.5's {@code Item.addInformation(stack, lines)}: the item's override, else no line. */
    public static void hoverText(Item item, ItemStack stack, List<String> lines) {
        Method own = HOVER.of(item);
        if (own != null) {
            Overrides.call(own, item, stack, lines);
        }
    }

    public static void hoverTextSuper(Item item, ItemStack stack, List<String> lines) {
    }

    /**
     * 1.2.5's {@code ItemStack.getItemNameandInformation()}: the stack's display name, then its item's lines, as a
     * menu screen's tooltip shows them.
     */
    public static List<String> lines(ItemStack stack) {
        List<String> lines = new ArrayList<>();
        Item item = stack.getItem();
        lines.add(displayName(item, stack));
        hoverText(item, stack, lines);
        return lines;
    }

    private static final Overrides ACHIEVEMENT = new Overrides("m_61186462");

    /**
     * An achievement's name, as Beta's toast and achievements screen show it ({@code CallSites}): a 1.2.5
     * achievement's own {@code getName()} (Forestry translates its name there), else the name Beta keeps.
     */
    public static String achievement(net.minecraft.stat.achievement.AchievementStat stat) {
        Method own = ACHIEVEMENT.of(stat);
        return own != null ? (String) Overrides.call(own, stat) : stat.key;
    }

    /** 1.2.5's {@code ItemStack.getRarity()}: its item's rarity for the stack. */
    public static Enum<?> rarity(ItemStack stack) {
        return Items.rarity(stack.getItem(), stack);
    }
}
