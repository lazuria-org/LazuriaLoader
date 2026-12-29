package lazuria.mods.bridge125.api.era.recipes;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.block.Block;
import net.minecraft.crafting.recipe.Recipe;
import net.minecraft.item.ItemStack;

/**
 * RedPower's covers: one recipe that is code alone cuts, hollows and joins every material. It is asked for each material and
 * shape, with the bluntest saw that cuts it, and by itself, and two to eight of a kind together.
 */
final class CoverRecipes {
    /** A cover's damage: its shape above its material. */
    private static final int SHAPE = 8;
    private static final int SHAPES = 48;
    private static final int MOST = 8;
    private static final int ROW = 3;
    private final Recipe recipe;
    private final int covers;
    private final ItemStack[] materials;
    private final List<ItemStack> saws = ShownRecipes.items("eloraam.base.ItemHandsaw");
    private final List<Recipe> all = new ArrayList<>();

    CoverRecipes(Recipe recipe) throws ReflectiveOperationException {
        this.recipe = recipe;
        Class<?> library = Class.forName(recipe.getClass().getName().replace("CoverRecipe", "CoverLib"), true, recipe.getClass()
                .getClassLoader());
        Field plate = library.getField("blockCoverPlate");
        covers = ((Block) plate.get(null)).id;
        Field known = library.getDeclaredField("materials");
        known.setAccessible(true);
        materials = (ItemStack[]) known.get(null);
        saws.sort(Comparator.comparingInt(CoverRecipes::sharpness));
    }

    private static int sharpness(ItemStack saw) {
        try {
            return (Integer) saw.getItem().getClass().getMethod("getSharpness").invoke(saw.getItem());
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
    }

    List<Recipe> all() {
        for (int material = 0; material < materials.length; material++) {
            if (materials[material] == null) {
                continue;
            }
            of(materials[material]);
            for (int shape = 0; shape < SHAPES; shape++) {
                of(new ItemStack(covers, 1, shape << SHAPE | material));
            }
        }
        return all;
    }

    private void of(ItemStack piece) {
        for (int width = 1; width <= 2; width++) { // the saw over it, then beside it
            Recipe cut = null;
            for (int i = 0; i < saws.size() && cut == null; i++) {
                cut = LaidTable.recipe(recipe, width, saws.get(i), piece);
            }
            add(cut);
        }
        for (int count = 1; count <= MOST; count++) {
            ItemStack[] laid = new ItemStack[count];
            java.util.Arrays.fill(laid, piece);
            add(LaidTable.recipe(recipe, Math.min(count, ROW), laid));
        }
    }

    private void add(Recipe found) {
        if (found != null) {
            all.add(found);
        }
    }
}
