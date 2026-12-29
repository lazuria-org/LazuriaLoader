package lazuria.mods.bridge125.api.era.recipes;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.crafting.recipe.Recipe;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/** EnderStorage's chest over three dyes, one recipe for all 4096 of its colours: shown with three of one dye, for each. */
final class DyedChests {
    private static final int DYES = 16;

    private DyedChests() {
    }

    static List<Recipe> all(Recipe recipe) {
        List<Recipe> out = new ArrayList<>();
        for (ItemStack chest : chests()) {
            for (int dye = 0; dye < DYES; dye++) {
                ItemStack each = new ItemStack(Item.DYE.id, 1, dye);
                Recipe found = LaidTable.recipe(recipe, 3, null, chest, null, each, each, each);
                if (found != null) {
                    out.add(found);
                }
            }
        }
        return out;
    }

    private static List<ItemStack> chests() {
        List<ItemStack> out = new ArrayList<>();
        for (net.minecraft.block.Block block : net.minecraft.block.Block.BY_ID) {
            if (block != null && block.getClass().getName().endsWith("codechicken.enderstorage.BlockEnderChest")) {
                out.add(new ItemStack(block.id, 1, 0));
            }
        }
        return out;
    }
}
