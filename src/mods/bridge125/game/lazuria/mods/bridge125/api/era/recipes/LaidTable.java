package lazuria.mods.bridge125.api.era.recipes;

import net.minecraft.crafting.recipe.Recipe;
import net.minecraft.crafting.recipe.ShapedRecipe;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.inventory.CraftingInventory;
import net.minecraft.inventory.menu.InventoryMenu;
import net.minecraft.item.ItemStack;

/** A table nobody has open, to ask a mod's recipe that is code alone what it makes of what lies there. */
final class LaidTable {
    private static final int SIDE = 3;

    private LaidTable() {
    }

    /** The recipe as Beta's shaped kind when it makes something of the things laid so, {@code width} in a row; else null. */
    static Recipe recipe(Recipe recipe, int width, ItemStack... laid) {
        CraftingInventory grid = new CraftingInventory(new InventoryMenu() {
            @Override
            public boolean isValid(PlayerEntity player) {
                return true;
            }
        }, SIDE, SIDE);
        for (int i = 0; i < laid.length; i++) {
            grid.setItem(i / width * SIDE + i % width, laid[i] == null ? null : laid[i].copy());
        }
        ItemStack result = recipe.matches(grid) ? recipe.getResult(grid) : null;
        return result == null ? null : new ShapedRecipe(width, (laid.length + width - 1) / width, filled(width, laid), result.copy());
    }

    private static ItemStack[] filled(int width, ItemStack[] laid) {
        ItemStack[] out = new ItemStack[(laid.length + width - 1) / width * width];
        for (int i = 0; i < laid.length; i++) {
            out[i] = laid[i] == null ? null : laid[i].copy();
        }
        return out;
    }
}
