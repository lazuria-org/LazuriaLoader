package lazuli.loader.tool.worldkit.game;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.crafting.CraftingManager;
import net.minecraft.crafting.recipe.ShapedRecipe;
import net.minecraft.item.ItemStack;

/**
 * The crafting recipes as 3x3 grids, read by field type since recipe classes differ per mod: a shaped
 * recipe's ingredients sit in its own width and height (its first two int fields that multiply to the
 * ingredient count; a recipe of tag-or-stack cells ({@link Ingredients}): its first two final int fields), any
 * other recipe's stacks fill the grid in order. A recipe whose stacks cannot be
 * read, or that needs more than nine, is left out.
 */
final class Recipes {
    /** One recipe: its result and the grid, row by row from the top ({@code null}: an empty cell). */
    static final class Grid {
        final ItemStack result;
        final ItemStack[] cells = new ItemStack[9];

        Grid(ItemStack result) {
            this.result = result;
        }
    }

    private Recipes() {
    }

    static List<Grid> all() {
        List<Grid> out = new ArrayList<>();
        for (Object recipe : CraftingManager.getInstance().getRecipes()) {
            try {
                Grid g = grid(recipe);
                if (g != null) {
                    out.add(g);
                }
            } catch (RuntimeException | LinkageError error) {
                // a recipe whose result or fields cannot be read is not shown
            }
        }
        return out;
    }

    private static Grid grid(Object recipe) {
        ItemStack result = ((net.minecraft.crafting.recipe.Recipe) recipe).getResult();
        if (result == null) {
            return null;
        }
        List<ItemStack> stacks = new ArrayList<>();
        List<Integer> ints = new ArrayList<>();
        List<Integer> fixed = new ArrayList<>();
        boolean either = false;
        for (Class<?> type = recipe.getClass(); type != null && type != Object.class; type = type.getSuperclass()) {
            for (Field f : type.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers())) {
                    continue;
                }
                try {
                    f.setAccessible(true);
                    Object v = f.get(recipe);
                    if (Ingredients.holds(v) && stacks.isEmpty()) {
                        stacks.addAll(Ingredients.cells(v));
                        either = true;
                    } else if (v instanceof ItemStack[] && stacks.isEmpty()) {
                        for (ItemStack s : (ItemStack[]) v) {
                            stacks.add(s);
                        }
                    } else if (v instanceof List && stacks.isEmpty()) {
                        for (Object s : (List<?>) v) {
                            stacks.add(s instanceof ItemStack ? (ItemStack) s : null);
                        }
                    } else if (f.getType() == int.class) {
                        (Modifier.isFinal(f.getModifiers()) ? fixed : ints).add(f.getInt(recipe));
                    }
                } catch (ReflectiveOperationException | RuntimeException error) {
                    // a field we cannot read adds nothing
                }
            }
        }
        if (stacks.isEmpty() || stacks.size() > 9 || stacks.stream().allMatch(s -> s == null)) {
            return null;
        }
        List<Integer> shape = recipe instanceof ShapedRecipe ? ints : either ? fixed : null;
        int width = 3;
        if (shape != null && shape.size() >= 2 && shape.get(0) * shape.get(1) == stacks.size()
                && shape.get(0) <= 3 && shape.get(1) <= 3) {
            width = shape.get(0);
        }
        Grid g = new Grid(result);
        for (int i = 0; i < stacks.size(); i++) {
            g.cells[i / width * 3 + i % width] = stacks.get(i);
        }
        return g;
    }
}
