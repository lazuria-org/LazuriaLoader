package lazuria.mods.bridge125.api.forge.oredict;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.block.Block;
import net.minecraft.crafting.recipe.Recipe;
import net.minecraft.inventory.CraftingInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/**
 * Forge 1.2.5's shapeless recipe whose ingredients may be ore dictionary names: each ingredient (an
 * item, block, stack or ore name) takes one stack of the grid, and the grid holds nothing else.
 */
public class ShapelessOreRecipe implements Recipe {
    private final ItemStack output;
    private final List<Object> input = new ArrayList<>();

    public ShapelessOreRecipe(Block result, Object... recipe) {
        this(new ItemStack(result), recipe);
    }

    public ShapelessOreRecipe(Item result, Object... recipe) {
        this(new ItemStack(result), recipe);
    }

    public ShapelessOreRecipe(ItemStack result, Object... recipe) {
        output = result.copy();
        for (Object in : recipe) {
            input.add(ShapedOreRecipe.ingredient(in));
        }
    }

    /** What it asks for, each a stack or the stacks of an ore name. */
    public Object[] asks() {
        return input.toArray();
    }

    @Override
    public ItemStack getResult(CraftingInventory grid) {
        return output.copy();
    }

    @Override
    public int size() {
        return input.size();
    }

    @Override
    public ItemStack getResult() {
        return output;
    }

    @Override
    public boolean matches(CraftingInventory grid) {
        List<Object> required = new ArrayList<>(input);
        for (int i = 0; i < grid.getSize(); i++) {
            ItemStack slot = grid.getItem(i);
            if (slot == null) {
                continue;
            }
            Object found = null;
            for (Object wanted : required) {
                found = found == null && ShapedOreRecipe.accepts(wanted, slot) ? wanted : found;
            }
            if (found == null) {
                return false;
            }
            required.remove(found);
        }
        return required.isEmpty();
    }
}
