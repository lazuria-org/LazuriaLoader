package lazuli.loader.adapter.bridge125.api.fml.common.registry;

import lazuli.loader.adapter.bridge125.api.ModLoader;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;

/**
 * Forge ModLoader's registry: the recipes, block entities and entities it registers, which are
 * ModLoader 1.2.5's own and go to the bridge's {@link ModLoader}.
 */
public final class FMLRegistry {
    private FMLRegistry() {
    }

    public static void addRecipe(ItemStack output, Object... recipe) {
        ModLoader.addRecipe(output, recipe);
    }

    public static void addShapelessRecipe(ItemStack output, Object... ingredients) {
        ModLoader.addShapelessRecipe(output, ingredients);
    }

    public static void registerTileEntity(Class<? extends BlockEntity> type, String id) {
        ModLoader.registerTileEntity(type, id);
    }

    public static void registerEntityID(Class<? extends Entity> type, String name, int id) {
        ModLoader.registerEntityID(type, name, id);
    }
}
