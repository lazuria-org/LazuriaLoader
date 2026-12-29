package lazuria.mods.stationapi.compat.recipes;

import java.util.ArrayList;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import lazuria.api.RecipeWrapper;

/**
 * The game's crafting recipe list, keeping who added each recipe ({@link RecipeOwners}) and who removed one
 * (docs/resolver/recipes.md, "Recipes"). It is the game's list in every other way: the game, StationAPI and the
 * mods add, sort and read it as before.
 */
public final class RecipeList extends ArrayList<Object> {
    private static final long serialVersionUID = 1L;
    public final transient Map<Object, String> owners = new IdentityHashMap<>();
    /** Each recipe a mod took out: the recipe, its owner, who took it out. */
    final transient List<Object[]> removed = new ArrayList<>();
    /** Counts the changes, so the list readers get ({@link RecipeView}) knows when to order itself again. */
    transient int version;

    public RecipeList(Collection<?> recipes) {
        super(recipes);
        recipes.forEach(r -> owners.put(r, RecipeOwners.GAME));
    }

    @Override
    public boolean add(Object recipe) {
        own(recipe);
        return super.add(recipe);
    }

    @Override
    public void add(int index, Object recipe) {
        own(recipe);
        super.add(index, recipe);
    }

    @Override
    public boolean addAll(Collection<?> recipes) {
        recipes.forEach(this::own);
        return super.addAll(recipes);
    }

    @Override
    public Object set(int index, Object recipe) {
        if (recipe instanceof RecipeWrapper && ((RecipeWrapper) recipe).original() == get(index)) {
            // No mod removed a recipe here. Restoring the old one would let it take both orientations again.
            version++;
            owners.put(recipe, owner(get(index)));
            return super.set(index, recipe);
        }
        own(recipe);
        Object old = super.set(index, recipe);
        if (old != recipe) {
            took(old);
        }
        return old;
    }

    @Override
    public Object remove(int index) {
        Object old = super.remove(index);
        took(old);
        return old;
    }

    @Override
    public boolean remove(Object recipe) {
        boolean had = super.remove(recipe);
        if (had) {
            took(recipe);
        }
        return had;
    }

    @Override
    public boolean removeIf(java.util.function.Predicate<? super Object> filter) {
        List<Object> gone = new ArrayList<>();
        forEach(r -> {
            if (filter.test(r)) {
                gone.add(r);
            }
        });
        boolean any = super.removeIf(filter);
        gone.forEach(this::took);
        return any;
    }

    /** The owner of a recipe the list holds or held; {@code game} for one it never saw added. */
    String owner(Object recipe) {
        return owners.getOrDefault(recipe, RecipeOwners.GAME);
    }

    @Override
    public void clear() {
        forEach(this::took);
        super.clear();
    }

    @Override
    public void sort(java.util.Comparator<? super Object> order) {
        version++;
        super.sort(order);
    }

    private void own(Object recipe) {
        version++;
        owners.putIfAbsent(recipe, RecipeOwners.current());
    }

    private void took(Object recipe) {
        version++;
        if (recipe != null) {
            removed.add(new Object[] {recipe, owner(recipe), RecipeOwners.current()});
        }
    }
}
