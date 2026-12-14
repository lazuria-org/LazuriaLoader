package lazuli.loader.adapter.bridge125.api.forge;

import net.minecraft.item.ItemStack;

/**
 * Forge 1.2.5's custom item renderer. Beta's renderers do not ask for one yet, so the bridge refuses
 * {@code MinecraftForgeClient.registerItemRenderer}; a mod may still implement the interface and
 * ask {@code MinecraftForgeClient.getItemRenderer}, which finds none.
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
