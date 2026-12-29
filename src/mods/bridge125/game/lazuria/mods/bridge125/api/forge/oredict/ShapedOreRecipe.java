package lazuria.mods.bridge125.api.forge.oredict;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.block.Block;
import net.minecraft.crafting.recipe.Recipe;
import net.minecraft.inventory.CraftingInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/**
 * Forge 1.2.5's shaped recipe whose ingredients may be ore dictionary names: an optional leading
 * {@code Boolean} (whether the mirrored shape counts too, by default it does), the rows as strings
 * or a string array, then pairs of a key character and an item, block, stack or ore name. An ore
 * name matches any stack registered under it, also ones registered later.
 */
public class ShapedOreRecipe implements Recipe {
    private final ItemStack output;
    private final Object[] input;
    private final int width;
    private final int height;
    private boolean mirrored = true;

    public ShapedOreRecipe(Block result, Object... recipe) {
        this(new ItemStack(result), recipe);
    }

    public ShapedOreRecipe(Item result, Object... recipe) {
        this(new ItemStack(result), recipe);
    }

    public ShapedOreRecipe(ItemStack result, Object... recipe) {
        output = result.copy();
        int i = 0;
        if (recipe[i] instanceof Boolean) {
            mirrored = (Boolean) recipe[i++];
        }
        List<String> rows = new ArrayList<>();
        if (recipe[i] instanceof String[]) {
            for (String row : (String[]) recipe[i++]) {
                rows.add(row);
            }
        } else {
            while (i < recipe.length && recipe[i] instanceof String) {
                rows.add((String) recipe[i++]);
            }
        }
        height = rows.size();
        width = rows.isEmpty() ? 0 : rows.get(0).length();
        Map<Character, Object> keys = new HashMap<>();
        for (; i + 1 < recipe.length; i += 2) {
            keys.put((Character) recipe[i], ingredient(recipe[i + 1]));
        }
        input = new Object[width * height];
        for (int y = 0; y < height; y++) {
            String row = rows.get(y);
            if (row.length() != width) {
                throw new IllegalArgumentException("Invalid shaped ore recipe: rows of different widths " + rows);
            }
            for (int x = 0; x < width; x++) {
                input[x + y * width] = keys.get(row.charAt(x));
            }
        }
    }

    /** A stack (a copy), or the live list of an ore name's stacks. */
    static Object ingredient(Object in) {
        if (in instanceof ItemStack) {
            return ((ItemStack) in).copy();
        } else if (in instanceof Item) {
            return new ItemStack((Item) in);
        } else if (in instanceof Block) {
            return new ItemStack((Block) in, 1, -1);
        } else if (in instanceof String) {
            return OreDictionary.getOres((String) in);
        }
        throw new IllegalArgumentException("Invalid ore recipe ingredient: " + in);
    }

    /** Its places from the top left, row by row: a stack, the stacks of an ore name, or null for none. */
    public Object[] places() {
        return input.clone();
    }

    public int width() {
        return width;
    }

    @Override
    public ItemStack getResult(CraftingInventory grid) {
        return output.copy();
    }

    @Override
    public int size() {
        return input.length;
    }

    @Override
    public ItemStack getResult() {
        return output;
    }

    @Override
    public boolean matches(CraftingInventory grid) {
        for (int x = 0; x <= 3 - width; x++) {
            for (int y = 0; y <= 3 - height; y++) {
                if (matches(grid, x, y, false) || mirrored && matches(grid, x, y, true)) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean matches(CraftingInventory grid, int left, int top, boolean mirror) {
        for (int x = 0; x < 3; x++) {
            for (int y = 0; y < 3; y++) {
                int dx = x - left;
                int dy = y - top;
                Object wanted = null;
                if (dx >= 0 && dy >= 0 && dx < width && dy < height) {
                    wanted = input[(mirror ? width - dx - 1 : dx) + dy * width];
                }
                if (!accepts(wanted, grid.getItem(x, y))) {
                    return false;
                }
            }
        }
        return true;
    }

    /** Whether a grid slot holds what an ingredient asks: nothing for none, else a matching stack. */
    static boolean accepts(Object wanted, ItemStack slot) {
        if (wanted instanceof ItemStack) {
            return same((ItemStack) wanted, slot);
        } else if (wanted instanceof List) {
            for (Object ore : (List<?>) wanted) {
                if (same((ItemStack) ore, slot)) {
                    return true;
                }
            }
            return false;
        }
        return slot == null;
    }

    /** The same item, and the same damage unless the ingredient's is -1 (any). */
    static boolean same(ItemStack wanted, ItemStack slot) {
        return slot != null && wanted.id == slot.id && (wanted.getDamage() == -1 || wanted.getDamage() == slot.getDamage());
    }
}
