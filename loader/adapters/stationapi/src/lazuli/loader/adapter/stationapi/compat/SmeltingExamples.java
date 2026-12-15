package lazuli.loader.adapter.stationapi.compat;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * The smelting plan's findings by stack (loader/docs/RESOLVER.md, "Recipes"): each input a recipe names (an item
 * id, a StationAPI stack, a Forge 1.2.5 id and metadata) is asked as a stack of one, and an input that recipes with
 * different outputs match is a {@code smelting.conflict} line with each owner, output and the plan's choice. A
 * StationAPI tag has no input of its own; it is asked by the other recipes' inputs.
 */
final class SmeltingExamples {
    private SmeltingExamples() {
    }

    static List<String> lines(RecipeGrids grids, List<int[]> inputs) {
        List<String> out = new ArrayList<>();
        for (int[] input : inputs) {
            Object stack = grids.stack(input[0], input[1]);
            List<Object[]> candidates = stack == null ? new ArrayList<>() : SmeltingPlan.candidates(stack);
            Set<String> outputs = new LinkedHashSet<>();
            List<String> parts = new ArrayList<>();
            for (Object[] c : candidates) {
                String made = SmeltingPlan.text(SmeltingPlan.describe(c[1]), grids);
                outputs.add(made);
                parts.add(c[0] + " " + made);
            }
            if (outputs.size() < 2) {
                continue;
            }
            Object[] chosen = SmeltingPlan.choose(candidates);
            out.add("smelting.conflict " + SmeltingPlan.input(input, grids) + ": " + String.join(" | ", parts) + " -> "
                    + chosen[0] + " " + SmeltingPlan.text(SmeltingPlan.describe(chosen[1]), grids) + " ("
                    + reason(candidates, chosen) + ")");
        }
        return out;
    }

    private static String reason(List<Object[]> candidates, Object[] chosen) {
        if (chosen != candidates.get(0)) {
            return "a mod of " + RecipeOwners.ecosystem((String) chosen[0]) + " ranks first";
        }
        return chosen[0].equals(RecipeOwners.GAME) ? "the game's recipe stays: no mod replaced it"
                : "found first, as in its ecosystem's furnace alone";
    }
}
