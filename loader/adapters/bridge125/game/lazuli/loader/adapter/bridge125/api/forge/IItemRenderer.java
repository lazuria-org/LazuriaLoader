package lazuli.loader.adapter.bridge125.api.forge;

import net.minecraft.item.ItemStack;

/**
 * Forge 1.2.5's custom item renderer: Beta's dropped item, menu slot and held item drawing ask the
 * one {@code MinecraftForgeClient.registerItemRenderer} registered for an item
 * ({@code api/era/ItemModels}). {@code FIRST_PERSON_MAP} is never asked: Beta draws its own map item
 * only, and a mod item is never drawn as one.
 */
public interface IItemRenderer {
    enum ItemRenderType {
        ENTITY, EQUIPPED, INVENTORY, FIRST_PERSON_MAP
    }

    enum ItemRendererHelper {
        ENTITY_ROTATION, ENTITY_BOBBING, EQUIPPED_BLOCK, BLOCK_3D, INVENTORY_BLOCK
    }

    boolean handleRenderType(ItemStack item, ItemRenderType type);

    boolean shouldUseRenderHelper(ItemRenderType type, ItemStack item, ItemRendererHelper helper);

    void renderItem(ItemRenderType type, ItemStack item, Object... data);
}
