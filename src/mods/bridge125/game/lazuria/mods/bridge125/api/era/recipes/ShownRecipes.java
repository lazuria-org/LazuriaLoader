package lazuria.mods.bridge125.api.era.recipes;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import lazuria.mods.bridge125.api.forge.oredict.ShapedOreRecipe;
import lazuria.mods.bridge125.api.forge.oredict.ShapelessOreRecipe;
import net.minecraft.crafting.CraftingManager;
import net.minecraft.crafting.recipe.Recipe;
import net.minecraft.crafting.recipe.ShapedRecipe;
import net.minecraft.crafting.recipe.ShapelessRecipe;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/**
 * The crafting recipes of 1.2.5's mods as Beta's two kinds, for a list that knows no other (rule {@code
 * bridge125.shown-recipes}). How Many Items reads the game's shaped and shapeless recipes; 1.2.5's mods have kinds of their
 * own (IC2's, Forge's by ore names, RedPower's covers, EnderStorage's dyes), and their recipes were blank there. The game
 * keeps and matches the mods' own: these are for showing alone. Where a place takes one of several things, the recipe is
 * there once for each of them.
 */
public final class ShownRecipes {
    private ShownRecipes() {
    }

    /** The table a crafting grid has room for. */
    private static final int ROOM = 9;
    /** The game's list as it was last read, by its recipes, and what is shown for it. */
    private static List<Object> read = Collections.emptyList();
    private static List<Object> shown = Collections.emptyList();

    /** Fills {@code tab} with the game's recipes as they are now, each of a kind Beta has not in Beta's kinds. */
    public static synchronized void table(List<Object> tab) {
        List<?> all = CraftingManager.getInstance().getRecipes();
        if (!all.equals(read)) {
            List<Object> out = new ArrayList<>(all.size());
            for (Object each : all) {
                if (each instanceof ShapedRecipe || each instanceof ShapelessRecipe) {
                    out.add(each);
                    continue;
                }
                try {
                    out.addAll(kinds((Recipe) each));
                } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                    out.add(each); // blank, as it was
                    System.out.println("[lazuria-loader] a recipe of " + each.getClass().getName() + " cannot be shown: " + error);
                }
            }
            out.removeIf(recipe -> ((Recipe) recipe).size() > ROOM); // another table's, as Better Than Wolves' anvil
            read = new ArrayList<>(all);
            shown = out;
        }
        if (!tab.equals(shown)) {
            tab.clear();
            tab.addAll(shown);
        }
    }

    private static List<Recipe> kinds(Recipe recipe) throws ReflectiveOperationException {
        if (recipe instanceof ShapedOreRecipe) {
            return shaped(recipe.getResult(), ((ShapedOreRecipe) recipe).width(), ((ShapedOreRecipe) recipe).places(), null);
        } else if (recipe instanceof ShapelessOreRecipe) {
            return shapeless(recipe.getResult(), ((ShapelessOreRecipe) recipe).asks(), null);
        }
        Class<?> type = recipe.getClass();
        switch (type.getSimpleName()) {
            case "AdvRecipe":
                return shaped(recipe.getResult(), type.getField("inputWidth").getInt(recipe), (Object[]) type.getField("input")
                        .get(recipe), type);
            case "AdvShapelessRecipe":
                return shapeless(recipe.getResult(), (Object[]) type.getField("input").get(recipe), type);
            case "CoverRecipe":
                return new CoverRecipes(recipe).all();
            case "EnderChestRecipe":
                return DyedChests.all(recipe);
            default:
                throw new ClassNotFoundException("no reader for it");
        }
    }

    private static List<Recipe> shaped(ItemStack result, int width, Object[] places, Class<?> ic2)
            throws ReflectiveOperationException {
        List<Recipe> out = new ArrayList<>();
        List<List<ItemStack>> all = choices(places, ic2);
        for (int turn = 0; turn < turns(all); turn++) {
            ItemStack[] laid = new ItemStack[places.length];
            for (int i = 0; i < laid.length; i++) {
                laid[i] = all.get(i) == null ? null : all.get(i).get(turn % all.get(i).size()).copy();
            }
            out.add(new ShapedRecipe(width, places.length / width, laid, result.copy()));
        }
        return out;
    }

    private static List<Recipe> shapeless(ItemStack result, Object[] asks, Class<?> ic2) throws ReflectiveOperationException {
        List<Recipe> out = new ArrayList<>();
        List<List<ItemStack>> all = choices(asks, ic2);
        for (int turn = 0; turn < turns(all); turn++) {
            List<ItemStack> laid = new ArrayList<>();
            for (List<ItemStack> each : all) {
                laid.add(each.get(turn % each.size()).copy());
            }
            out.add(new ShapelessRecipe(result.copy(), laid));
        }
        return out;
    }

    /** So many recipes that each thing a place takes is in one; none when a place takes nothing the pack has. */
    private static int turns(List<List<ItemStack>> all) {
        int most = 1;
        for (List<ItemStack> each : all) {
            most = each == null ? most : each.isEmpty() || most == 0 ? 0 : Math.max(most, each.size());
        }
        return most;
    }

    private static List<List<ItemStack>> choices(Object[] places, Class<?> ic2) throws ReflectiveOperationException {
        List<List<ItemStack>> out = new ArrayList<>();
        for (Object place : places) {
            out.add(place == null ? null : choices(place, ic2));
        }
        return out;
    }

    /** What a place takes. IC2 knows ore names by its own reading, and takes a thing it charges at any charge. */
    private static List<ItemStack> choices(Object place, Class<?> ic2) throws ReflectiveOperationException {
        List<?> stacks = place instanceof ItemStack ? Collections.singletonList(place) : place instanceof List ? (List<?>) place
                : (List<?>) resolve(ic2).invoke(null, place);
        Class<?> electric = ic2 == null ? null : Class.forName(ic2.getName().replaceFirst("common[.]Adv.*", "api.IElectricItem"),
                false, ic2.getClassLoader());
        List<ItemStack> out = new ArrayList<>();
        for (Object each : stacks) {
            ItemStack stack = ((ItemStack) each).copy();
            stack.size = 1;
            out.add(electric != null && electric.isInstance(stack.getItem()) ? new ItemStack(stack.id, 1, -1) : stack);
        }
        return out;
    }

    private static Method resolve(Class<?> ic2) throws ReflectiveOperationException {
        return Class.forName(ic2.getName().replace("AdvShapelessRecipe", "AdvRecipe"), true, ic2.getClassLoader())
                .getMethod("resolveOreDict", Object.class);
    }

    /** The first item of a class of that name, as the pack numbers it. */
    static List<ItemStack> items(String type) {
        List<ItemStack> out = new ArrayList<>();
        for (Item item : Item.BY_ID) {
            for (Class<?> at = item == null ? null : item.getClass(); at != null; at = at.getSuperclass()) {
                if (at.getName().endsWith(type)) {
                    out.add(new ItemStack(item.id, 1, 0));
                    break;
                }
            }
        }
        return out;
    }
}
