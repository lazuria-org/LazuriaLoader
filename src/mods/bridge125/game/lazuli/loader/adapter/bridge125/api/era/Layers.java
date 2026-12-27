package lazuli.loader.adapter.bridge125.api.era;

import java.lang.reflect.Method;
import net.minecraft.client.render.ItemInHandRenderer;
import net.minecraft.client.render.TextRenderer;
import net.minecraft.client.render.entity.ItemRenderer;
import net.minecraft.client.render.texture.TextureManager;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/**
 * 1.2.5's items drawn in several passes ({@code requiresMultipleRenderPasses}): each pass with its own
 * sprite ({@code getIconFromDamageForRenderPass}) and colour ({@code getColorFromDamage(meta, pass)}),
 * as many as Forge's {@code getRenderPasses(meta)}. While 1.2.5 mods are installed Beta's dropped
 * item, menu slot and held item drawing open here (the loader's {@code ItemModelSites}): for such an
 * item Beta's own drawing runs once per pass, taking the pass's sprite ({@code CallSites}) and colour
 * (Beta's {@code getDisplayColor}, which the bridge adds to the mod class, asks the pass). A mod
 * item's overrides keep the 1.2.5 methods' intermediary names.
 */
public final class Layers {
    private static final Overrides LAYERED = new Overrides("m_87139855");
    private static final Overrides SPRITE = new Overrides("m_89388115", int.class, int.class);
    private static final Overrides PASSES = new Overrides("getRenderPasses", int.class);
    private static final Overrides COLOR = new Overrides("m_73217034", int.class, int.class);
    private static final Overrides ICON = new Overrides("getIconIndex", ItemStack.class, int.class,
            net.minecraft.entity.mob.player.PlayerEntity.class, ItemStack.class, int.class);
    private static int pass = -1;

    private Layers() {
    }

    /** The pass being drawn, 0 outside a layered drawing (1.2.5 colours a one-pass item as pass 0). */
    public static int pass() {
        return Math.max(pass, 0);
    }

    /** Whether the stack's item is drawn in passes and none is being drawn yet. */
    private static boolean starts(ItemStack stack) {
        return stack != null && pass < 0 && stack.getItem() != null && layered(stack.getItem());
    }

    /** 1.2.5's {@code requiresMultipleRenderPasses()}: the item's override, else false. */
    public static boolean layered(Item item) {
        Method own = LAYERED.of(item);
        return own != null && (Boolean) Overrides.call(own, item);
    }

    public static boolean layeredSuper(Item item) {
        return false;
    }

    /** Forge's {@code getRenderPasses(meta)}: the item's override, else 2 for a layered item and 1 for another. */
    public static int passes(Item item, int metadata) {
        Method own = PASSES.of(item);
        return own != null ? (Integer) Overrides.call(own, item, metadata) : passesSuper(item, metadata);
    }

    public static int passesSuper(Item item, int metadata) {
        return layered(item) ? 2 : 1;
    }

    /** The sprite Beta's drawing takes: the pass's while a layered item is drawn, else the stack's. */
    public static int sprite(ItemStack stack) {
        return pass < 0 ? stack.getSprite() : passSprite(stack);
    }

    public static int sprite(MobEntity holder, ItemStack stack) {
        return pass < 0 ? holder.getItemSprite(stack) : passSprite(stack);
    }

    /** 1.2.5's {@code getIconFromDamageForRenderPass(meta, pass)}: the item's override, else its sprite. */
    public static int passSprite(Item item, int metadata, int pass) {
        Method own = SPRITE.of(item);
        return own != null ? (Integer) Overrides.call(own, item, metadata, pass) : item.getSprite(metadata);
    }

    public static int passSpriteSuper(Item item, int metadata, int pass) {
        return item.getSprite(metadata);
    }

    /**
     * A mod's call of 1.2.5's {@code getColorFromDamage(meta, pass)}: the item's override, else Beta's
     * {@code getDisplayColor(meta)}, which answers white as 1.2.5's default does for an item that colours nothing.
     */
    public static int color(Item item, int metadata, int pass) {
        Method own = COLOR.of(item);
        return own != null ? (Integer) Overrides.call(own, item, metadata, pass) : item.getDisplayColor(metadata);
    }

    public static int colorSuper(Item item, int metadata, int pass) {
        return 0xFFFFFF;
    }

    /**
     * A mod's call of Forge's {@code getIconIndex(stack, pass, player, using, useLeft)} (IC2's BuildCraft triggers):
     * the item's override, else the stack's sprite, as Forge's default answers through {@code getIconIndex(stack)}.
     */
    public static int icon(Item item, ItemStack stack, int pass, net.minecraft.entity.mob.player.PlayerEntity player,
            ItemStack using, int useLeft) {
        Method own = ICON.of(item);
        return own != null ? (Integer) Overrides.call(own, item, stack, pass, player, using, useLeft)
                : iconSuper(item, stack, pass, player, using, useLeft);
    }

    public static int iconSuper(Item item, ItemStack stack, int pass, net.minecraft.entity.mob.player.PlayerEntity player,
            ItemStack using, int useLeft) {
        return stack.getSprite();
    }

    private static int passSprite(ItemStack stack) {
        Item item = stack.getItem();
        Method own = SPRITE.of(item);
        return own != null ? (Integer) Overrides.call(own, item, stack.getMetadata(), pass) : stack.getSprite();
    }

    public static boolean entity(ItemRenderer renderer, ItemEntity entity, double x, double y, double z, float yaw,
            float tickDelta) {
        if (!starts(entity.item)) {
            return false;
        }
        for (int at = 0; at < passes(entity.item.getItem(), entity.item.getMetadata()); at++) {
            pass = at;
            try {
                renderer.render(entity, x, y, z, yaw, tickDelta);
            } finally {
                pass = -1;
            }
        }
        return true;
    }

    public static boolean inventory(ItemRenderer renderer, TextRenderer text, TextureManager textures, ItemStack stack,
            int x, int y) {
        if (!starts(stack)) {
            return false;
        }
        for (int at = 0; at < passes(stack.getItem(), stack.getMetadata()); at++) {
            pass = at;
            try {
                renderer.renderGuiItem(text, textures, stack.id, stack.getMetadata(), passSprite(stack), x, y);
            } finally {
                pass = -1;
            }
        }
        return true;
    }

    public static boolean equipped(ItemInHandRenderer renderer, MobEntity holder, ItemStack stack) {
        if (!starts(stack)) {
            return false;
        }
        for (int at = 0; at < passes(stack.getItem(), stack.getMetadata()); at++) {
            pass = at;
            try {
                renderer.render(holder, stack);
            } finally {
                pass = -1;
            }
        }
        return true;
    }
}
