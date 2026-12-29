package lazuria.mods.bridge125.api;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import lazuria.api.RecipeWrapper;
import lazuria.core.MirroredGrids;
import net.minecraft.crafting.recipe.ShapedRecipe;
import net.minecraft.inventory.CraftingInventory;
import net.minecraft.item.ItemStack;

/** Recipe priority can change after registration. The grid must distinguish the two tools in either order. */
final class DrawnRecipes {
    private DrawnRecipes() {
    }

    /** Read the shape once per recipe. A classic pack has hundreds of thousands of pairs. */
    static void order(List<Object> recipes) {
        Shape[] shapes = new Shape[recipes.size()];
        for (int late = 0; late < shapes.length; late++) {
            Object recipe = recipes.get(late);
            if (recipe == null || recipe.getClass() != ShapedRecipe.class) {
                continue;
            }
            Shape b = shapes[late] = new Shape((ShapedRecipe) recipe);
            for (int early = 0; early < late; early++) {
                Shape a = shapes[early];
                if (a == null || a.width != b.width || !MirroredGrids.hides(a.cells, b.cells, a.width, DrawnRecipes::alike)) {
                    continue;
                }
                ItemStack first = a.recipe.getResult();
                ItemStack second = b.recipe.getResult();
                if (first.id != second.id || first.getMetadata() != second.getMetadata()) {
                    a.rivals.add(b.recipe);
                    b.rivals.add(a.recipe);
                    ModLoader.getLogger().info("1.2.5 bridge: make " + first.getTranslationKey() + " and "
                            + second.getTranslationKey() + " as drawn");
                }
            }
        }
        for (int i = 0; i < shapes.length; i++) {
            if (shapes[i] != null && !shapes[i].rivals.isEmpty()) {
                recipes.set(i, new Drawn(shapes[i]));
            }
        }
    }

    private static boolean alike(ItemStack a, ItemStack b) {
        return a.id == b.id && (a.getMetadata() == b.getMetadata() || a.getMetadata() == -1 || b.getMetadata() == -1);
    }

    /** The recipe's width (0), its height (1) or its cells (2): instance fields, found by their kind as names differ. */
    private static Object read(Object recipe, int part) {
        int numbers = 0;
        for (Field field : ShapedRecipe.class.getDeclaredFields()) {
            boolean cells = field.getType() == ItemStack[].class;
            if (!Modifier.isStatic(field.getModifiers()) && (cells ? part == 2 : field.getType() == int.class && numbers++ == part)) {
                try {
                    field.setAccessible(true);
                    return field.get(recipe);
                } catch (IllegalAccessException error) {
                    throw new IllegalStateException("1.2.5 bridge: a recipe's cells", error);
                }
            }
        }
        throw new IllegalStateException("1.2.5 bridge: a recipe without part " + part);
    }

    private static final class Shape {
        final ShapedRecipe recipe;
        final int width;
        final ItemStack[] cells;
        final List<ShapedRecipe> rivals = new ArrayList<>();

        Shape(ShapedRecipe recipe) {
            this.recipe = recipe;
            width = (Integer) read(recipe, 0);
            cells = (ItemStack[]) read(recipe, 2);
        }
    }

    /** A wildcard still takes either orientation where the other recipe does not match. */
    private static final class Drawn extends ShapedRecipe implements RecipeWrapper {
        private final Shape shape;

        Drawn(Shape shape) {
            super(shape.width, shape.cells.length / shape.width, shape.cells, shape.recipe.getResult());
            this.shape = shape;
        }

        @Override
        public Object original() {
            return shape.recipe;
        }

        @Override
        public boolean matches(CraftingInventory grid) {
            if (!super.matches(grid)) {
                return false;
            }
            for (ShapedRecipe rival : shape.rivals) {
                if (rival.matches(grid)) {
                    return drawn(grid);
                }
            }
            return true;
        }

        private boolean drawn(CraftingInventory grid) {
            int width = shape.width;
            int height = shape.cells.length / width;
            for (int x = 0; x <= 3 - width; x++) {
                for (int y = 0; y <= 3 - height; y++) {
                    if (drawnAt(grid, x, y, height)) {
                        return true;
                    }
                }
            }
            return false;
        }

        private boolean drawnAt(CraftingInventory grid, int left, int top, int height) {
            int width = shape.width;
            for (int i = 0; i < 9; i++) {
                int x = i % 3 - left;
                int y = i / 3 - top;
                ItemStack asked = x < 0 || y < 0 || x >= width || y >= height ? null : shape.cells[y * width + x];
                ItemStack laid = grid.getItem(i % 3, i / 3); // null outside a grid of two by two
                if (asked == null || laid == null ? asked != laid
                        : asked.id != laid.id || asked.getMetadata() != -1 && asked.getMetadata() != laid.getMetadata()) {
                    return false;
                }
            }
            return true;
        }
    }
}
