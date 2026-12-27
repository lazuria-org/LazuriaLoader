package lazuria.mods.stationapi.compat.recipes;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Rule {@code recipes.readers} (docs/resolver/recipes.md, "Recipes"): the order of the recipe list mods read
 * ({@link RecipeView}), settled from the example grids the plan asked ({@link RecipeConflicts#find}). A mod that
 * walks the list and takes the first recipe a grid matches (a recipe viewer, Crafting Table II, Tube Stuff's
 * auto-crafting table, Project Beta Expanded's stack crafting) gets the recipe the crafting grid gives.
 */
public final class RecipeReaders {
    private static final int PASSES = 4;
    private final Set<Object> chosen = Collections.newSetFromMap(new IdentityHashMap<>());
    private final Set<Object> overruled = Collections.newSetFromMap(new IdentityHashMap<>());
    /** Each grid recipes with different outputs match: its matching recipes, then the plan's choice. */
    private final List<Object[]> conflicts = new ArrayList<>();

    /** One example grid: the recipe it is the example of, the recipes it matches, the plan's choice. */
    public void grid(Object recipe, List<Object> matching, Object choice, boolean outputsDiffer, boolean sameOutput) {
        chosen.add(choice);
        if (outputsDiffer) {
            conflicts.add(new Object[] {matching, choice});
            if (choice != recipe && !sameOutput) {
                overruled.add(recipe);
            }
        }
    }

    /** Settles the readers' list of {@code list}; returns the finding lines. */
    public List<String> orderReaders(RecipeList list, RecipeGrids grids) {
        Set<Object> hide = Collections.newSetFromMap(new IdentityHashMap<>());
        hide.addAll(overruled);
        hide.removeAll(chosen);
        List<Object> order = new ArrayList<>();
        for (Object recipe : list) {
            if (!hide.contains(recipe)) {
                order.add(recipe);
            }
        }
        List<Object[]> moves = new ArrayList<>();
        for (int pass = 0; pass < PASSES && reorder(order, moves); pass++) {
            // each pass moves the plan's choice ahead of a recipe a reader would find first
        }
        List<String> lines = new ArrayList<>();
        for (Object[] conflict : conflicts) {
            Object first = first(order, positions(order), conflict);
            if (first != conflict[1]) {
                lines.add("recipes.readers-differ " + grids.output(conflict[1], null) + ": a mod walking the list finds "
                        + list.owner(first) + " " + grids.output(first, null) + " first");
            }
        }
        RecipeView.of(list).arrange(hide, moves);
        lines.add("recipes.readers " + (conflicts.size() - lines.size()) + " of " + conflicts.size()
                + " grids: a mod walking the list finds the plan's recipe first; " + hide.size()
                + " recipes the plan overrules left out");
        return lines;
    }

    /** One pass: the plan's choice goes before the recipe a reader would find first; whether anything moved. */
    private boolean reorder(List<Object> order, List<Object[]> moves) {
        boolean moved = false;
        for (Object[] conflict : conflicts) {
            Map<Object, Integer> at = positions(order);
            Object first = first(order, at, conflict);
            Integer chosenAt = at.get(conflict[1]);
            if (first != conflict[1] && first != null && chosenAt != null) {
                order.remove((int) chosenAt);
                order.add(at.get(first), conflict[1]);
                moves.add(new Object[] {conflict[1], first});
                moved = true;
            }
        }
        return moved;
    }

    /** The recipe of a conflict a reader finds first in the order; null when none is listed. */
    private static Object first(List<Object> order, Map<Object, Integer> at, Object[] conflict) {
        Object first = null;
        int best = Integer.MAX_VALUE;
        for (Object recipe : (List<?>) conflict[0]) {
            Integer index = at.get(recipe);
            if (index != null && index < best) {
                best = index;
                first = recipe;
            }
        }
        return first;
    }

    private static Map<Object, Integer> positions(List<Object> order) {
        Map<Object, Integer> at = new IdentityHashMap<>();
        for (int i = 0; i < order.size(); i++) {
            at.put(order.get(i), i);
        }
        return at;
    }
}
