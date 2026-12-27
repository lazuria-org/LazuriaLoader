package lazuria.mods.stationapi.compat.recipes;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The recipe plan (docs/resolver/recipes.md, "Recipes"): the crafting lookup takes the plan's recipe for a grid,
 * not the first one in registration order. Of the recipes a grid matches, a mod's recipe whose ecosystem (or the
 * player's {@code [recipes] first}) ranks below another matching mod's leaves the choice; the first left in the
 * list wins, as the game's lookup chooses. With one ecosystem nothing leaves: the lookup is the game's.
 * Where the game's start ends, {@link #settleRecipes} names each conflict and puts the plan's fingerprint in what
 * a host sends its guests.
 */
public final class RecipePlan {
    private static final ThreadLocal<Object[]> PREPARED = new ThreadLocal<>();
    private static volatile Method matches;

    private RecipePlan() {
    }

    /** The crafting manager's new recipe list, as the plan's. */
    public static List<?> own(List<?> recipes) {
        return recipes instanceof RecipeList ? recipes : new RecipeList(recipes);
    }

    /** What the crafting manager's getter gives a mod that reads the list: the plan's order ({@link RecipeView}). */
    public static List<?> readers(List<?> recipes) {
        return recipes instanceof RecipeList ? RecipeView.of((RecipeList) recipes) : recipes;
    }

    /** Called at the head of the crafting lookup: the list the lookup walks for this grid. */
    public static void prepare(List<?> recipes, Object grid) {
        PREPARED.remove();
        if (!(recipes instanceof RecipeList) || grid == null) {
            return;
        }
        List<Object> matching = new ArrayList<>();
        for (Object recipe : recipes) {
            if (matches(recipe, grid)) {
                matching.add(recipe);
            }
        }
        Object chosen = planChoice((RecipeList) recipes, matching);
        if (chosen != null && chosen != matching.get(0)) {
            PREPARED.set(new Object[] {recipes, Collections.singletonList(chosen)});
        }
    }

    /** The list the lookup reads: the prepared one for this grid, else the game's. */
    public static List<?> current(List<?> recipes) {
        Object[] prepared = PREPARED.get();
        return prepared != null && prepared[0] == recipes ? (List<?>) prepared[1] : recipes;
    }

    /** The plan's recipe among those a grid matches, or null when none matches. */
    public static Object planChoice(RecipeList list, List<Object> matching) {
        if (matching.size() < 2) {
            return matching.isEmpty() ? null : matching.get(0);
        }
        int best = Integer.MAX_VALUE;
        for (Object recipe : matching) {
            String owner = list.owner(recipe);
            if (!owner.equals(RecipeOwners.GAME)) {
                best = Math.min(best, RecipeOwners.rank(owner));
            }
        }
        for (Object recipe : matching) {
            String owner = list.owner(recipe);
            if (owner.equals(RecipeOwners.GAME) || RecipeOwners.rank(owner) == best) {
                return recipe;
            }
        }
        return matching.get(0);
    }

    private static boolean matches(Object recipe, Object grid) {
        try {
            Method method = matches;
            if (method == null) {
                Class<?> type = Class.forName(RecipeGrids.RECIPE, false, recipe.getClass().getClassLoader());
                method = type.getMethod("m_52363298", Class.forName(RecipeGrids.INVENTORY, false, type.getClassLoader()));
                matches = method;
            }
            return (Boolean) method.invoke(recipe, grid);
        } catch (ReflectiveOperationException | RuntimeException error) {
            return false;
        }
    }

    /**
     * Names each conflict where the game's start ends: a mod's removal of another ecosystem's recipe its owner
     * outranks is undone; each grid two recipes with different outputs match is a {@code recipes.conflict} line
     * with both owners and the plan's choice. The lines go to {@code resolver-recipes.txt} beside the id record,
     * and their SHA-256 into the host's plan lines ({@code plan recipes <hash>}).
     */
    public static void settleRecipes(ClassLoader loader) throws ReflectiveOperationException, java.io.IOException {
        Class<?> manager = Class.forName(RecipeSites.CRAFTING.replace('/', '.'), true, loader);
        Object instance = manager.getMethod("m_32081319").invoke(null);
        java.lang.reflect.Field field = manager.getDeclaredField("f_45072696");
        field.setAccessible(true);
        if (!(field.get(instance) instanceof RecipeList)) {
            return;
        }
        RecipeList list = (RecipeList) field.get(instance);
        RecipeGrids grids = new RecipeGrids(loader);
        List<String> lines = new ArrayList<>(RecipeConflicts.removals(list, grids));
        RecipeReaders readers = new RecipeReaders();
        lines.addAll(RecipeConflicts.find(list, grids, readers));
        lines.addAll(readers.orderReaders(list, grids));
        lines.addAll(SmeltingPlan.lines(grids));
        Collections.sort(lines);
        RecipeConflicts.write(lines);
    }
}
