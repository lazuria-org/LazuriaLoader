package lazuli.loader.adapter.stationapi.compat;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** The recipe plan's choice among the recipes one grid matches (loader/docs/RESOLVER.md, "Recipes"). */
public final class RecipePlanTests {
    private RecipePlanTests() {
    }

    /** Of two mods' recipes, the classic one wins over StationAPI's and StationAPI's over 1.2.5's, in any order. */
    public static void testTheHigherRankedEcosystemsRecipeWins() {
        RecipeList list = list("stationapi:nfc", "classic:mod_zipline", "bridge-1.2.5:mod_IC2");
        List<Object> all = Arrays.asList(list.toArray());
        check(RecipePlan.planChoice(list, all) == all.get(1), "the classic recipe does not win");
        check(RecipePlan.planChoice(list, Arrays.asList(all.get(2), all.get(0))) == all.get(0),
                "StationAPI's recipe does not win over 1.2.5's");
    }

    /** One ecosystem keeps the game's lookup: the first registered wins, the game's own recipe included. */
    public static void testOneEcosystemKeepsTheFirstMatch() {
        RecipeList list = list("stationapi:nfc", "stationapi:splitwoods");
        List<Object> all = Arrays.asList(list.toArray());
        check(RecipePlan.planChoice(list, all) == all.get(0), "the first registered lost in one ecosystem");
        RecipeList game = list("game", "classic:mod_EE", "stationapi:nfc");
        List<Object> mixed = Arrays.asList(game.toArray());
        check(RecipePlan.planChoice(game, mixed) == mixed.get(0), "the game's recipe lost to a mod's that did not remove it");
    }

    /** {@code [recipes] first} puts a mod ahead of the ecosystem order. */
    public static void testThePlayersFirstModWins() {
        System.setProperty("lazuli.loader.resolve.recipes-first", "nfc");
        try {
            RecipeList list = list("classic:mod_zipline", "stationapi:nfc");
            List<Object> all = Arrays.asList(list.toArray());
            check(RecipePlan.planChoice(list, all) == all.get(1), "the player's first mod did not win");
        } finally {
            System.clearProperty("lazuli.loader.resolve.recipes-first");
        }
    }

    /** A recipe list whose recipes are owned in order by the given owners. */
    private static RecipeList list(String... owners) {
        RecipeList list = new RecipeList(Collections.emptyList());
        for (String owner : owners) {
            Object recipe = new Object();
            list.owners.put(recipe, owner);
            list.add(recipe);
        }
        return list;
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
