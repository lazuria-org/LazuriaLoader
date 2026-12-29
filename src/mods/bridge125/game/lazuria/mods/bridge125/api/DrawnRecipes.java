package lazuria.mods.bridge125.api;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.List;
import lazuria.core.MirroredGrids;
import net.minecraft.crafting.recipe.ShapedRecipe;
import net.minecraft.inventory.CraftingInventory;
import net.minecraft.item.ItemStack;

/**
 * Two mods can draw one recipe as the other's mirror image: iron over a stick to its right, and to its left. Beta takes
 * a recipe either way round, so the one added first made both, and the other's tool could not be had at all. The later
 * one goes before it and is taken as it is drawn alone ({@code recipes.as-drawn}).
 */
final class DrawnRecipes {
    private DrawnRecipes() {
    }

    /** Once every mod has added its recipes and their ingredients are Beta's. */
    static void order(List<Object> recipes) {
        for (int late = 1; late < recipes.size(); late++) {
            if (recipes.get(late).getClass() != ShapedRecipe.class) {
                continue;
            }
            int early = hiding(recipes, late);
            if (early >= 0) {
                ShapedRecipe hidden = (ShapedRecipe) recipes.remove(late);
                recipes.add(early, new Drawn(hidden));
                ModLoader.getLogger().info("1.2.5 bridge: " + hidden.getResult().getTranslationKey() + " is made as it is drawn, "
                        + ((ShapedRecipe) recipes.get(early + 1)).getResult().getTranslationKey() + " as its mirror image");
            }
        }
    }

    /** The recipe before this one that makes another thing of what this one is drawn as, or -1. */
    private static int hiding(List<Object> recipes, int late) {
        ShapedRecipe hidden = (ShapedRecipe) recipes.get(late);
        int width = (Integer) read(hidden, 0);
        ItemStack[] cells = (ItemStack[]) read(hidden, 2);
        for (int i = 0; i < late; i++) {
            if (recipes.get(i).getClass() == ShapedRecipe.class && (Integer) read(recipes.get(i), 0) == width
                    && MirroredGrids.hides((ItemStack[]) read(recipes.get(i), 2), cells, width, DrawnRecipes::alike)) {
                ItemStack made = ((ShapedRecipe) recipes.get(i)).getResult();
                ItemStack lost = hidden.getResult();
                return made.id == lost.id && made.getMetadata() == lost.getMetadata() ? -1 : i;
            }
        }
        return -1;
    }

    private static boolean alike(ItemStack a, ItemStack b) {
        return a.id == b.id && (a.getMetadata() == b.getMetadata() || a.getMetadata() == -1 || b.getMetadata() == -1);
    }

    /** The recipe's width (0), its height (1) or its cells (2): private fields, found by their kind as names differ. */
    private static Object read(Object recipe, int part) {
        int numbers = 0;
        for (Field field : ShapedRecipe.class.getDeclaredFields()) {
            boolean cells = field.getType() == ItemStack[].class;
            if (Modifier.isPrivate(field.getModifiers()) && (cells ? part == 2 : field.getType() == int.class && numbers++ == part)) {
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

    /** Still a recipe of the game's own class for what lists recipes. */
    private static final class Drawn extends ShapedRecipe {
        private final int width;
        private final ItemStack[] cells;

        Drawn(ShapedRecipe recipe) {
            super((Integer) read(recipe, 0), (Integer) read(recipe, 1),
                    (ItemStack[]) read(recipe, 2), recipe.getResult());
            width = (Integer) read(recipe, 0);
            cells = (ItemStack[]) read(recipe, 2);
        }

        @Override
        public boolean matches(CraftingInventory grid) {
            int height = cells.length / width;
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
            for (int i = 0; i < 9; i++) {
                int x = i % 3 - left;
                int y = i / 3 - top;
                ItemStack asked = x < 0 || y < 0 || x >= width || y >= height ? null : cells[y * width + x];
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
