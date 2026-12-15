package lazuli.loader.adapter.stationapi.compat;

import java.util.AbstractList;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The recipe list a mod reads (loader/docs/RESOLVER.md, "Recipes"): what the crafting manager's getter returns
 * with the plan in place. A recipe viewer, Crafting Table II or an auto-crafting table walks it and takes the first
 * recipe a grid matches; here that first match is the plan's choice. Settled where the game's start ends
 * ({@link RecipeReaders}): a recipe the plan overrules on its own example grid and chooses on none is left out,
 * and a recipe the plan chooses over one listed before it goes just before that one. Until then, and with no
 * conflict, it is the game's list in its order. Each write goes to the game's list.
 */
final class RecipeView extends AbstractList<Object> {
    private final RecipeList base;
    /** Recipes readers do not see. */
    private final Set<Object> hidden = Collections.newSetFromMap(new IdentityHashMap<>());
    /** Each move: the recipe the plan chooses, and the recipe it goes before. */
    private final List<Object[]> moves = new ArrayList<>();
    private Object[] order = new Object[0];
    private int seen = -1;

    RecipeView(RecipeList base) {
        this.base = base;
    }

    /** The order readers get from now on. */
    synchronized void arrange(Set<Object> hide, List<Object[]> before) {
        hidden.clear();
        hidden.addAll(hide);
        moves.clear();
        moves.addAll(before);
        seen = -1;
    }

    /** The list readers walk, ordered as settled. */
    synchronized Object[] order() {
        if (seen == base.version) {
            return order;
        }
        List<Object> out = new ArrayList<>(base.size());
        for (Object recipe : base) {
            if (!hidden.contains(recipe)) {
                out.add(recipe);
            }
        }
        for (Object[] move : moves) {
            int chosen = index(out, move[0]);
            int other = index(out, move[1]);
            if (chosen > other && other >= 0) {
                out.remove(chosen);
                out.add(other, move[0]);
            }
        }
        order = out.toArray();
        seen = base.version;
        return order;
    }

    @Override
    public Object get(int index) {
        return order()[index];
    }

    @Override
    public int size() {
        return order().length;
    }

    @Override
    public boolean add(Object recipe) {
        return base.add(recipe);
    }

    @Override
    public void add(int index, Object recipe) {
        Object[] now = order();
        base.add(index < now.length ? baseIndex(now[index]) : base.size(), recipe);
    }

    @Override
    public Object set(int index, Object recipe) {
        return base.set(baseIndex(order()[index]), recipe);
    }

    @Override
    public Object remove(int index) {
        return base.remove(baseIndex(order()[index]));
    }

    @Override
    public boolean remove(Object recipe) {
        int at = baseIndex(recipe);
        return at >= 0 && base.remove(at) != null;
    }

    @Override
    public void clear() {
        base.clear();
    }

    @Override
    public void sort(java.util.Comparator<? super Object> order) {
        base.sort(order);
    }

    /** The plan's view of each recipe list readers see, so a view is made once per list. */
    private static final Map<RecipeList, RecipeView> VIEWS = Collections.synchronizedMap(new IdentityHashMap<>());

    static RecipeView of(RecipeList list) {
        return VIEWS.computeIfAbsent(list, RecipeView::new);
    }

    private int baseIndex(Object recipe) {
        return index(base, recipe);
    }

    private static int index(List<Object> list, Object recipe) {
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i) == recipe) {
                return i;
            }
        }
        return -1;
    }
}
