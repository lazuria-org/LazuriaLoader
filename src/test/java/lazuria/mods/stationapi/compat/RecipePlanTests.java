package lazuria.mods.stationapi.compat;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import lazuria.mods.stationapi.compat.recipes.ClassicSmelting;
import lazuria.mods.stationapi.compat.recipes.RecipeGrids;
import lazuria.mods.stationapi.compat.recipes.RecipeList;
import lazuria.mods.stationapi.compat.recipes.RecipePlan;
import lazuria.mods.stationapi.compat.recipes.RecipeReaders;
import lazuria.mods.stationapi.compat.recipes.SmeltingPlan;
import lazuria.mods.stationapi.compat.recipes.SmeltingTable;

/** The recipe plan's choice among the recipes one grid matches (docs/resolver/recipes.md, "Recipes"). */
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
        System.setProperty("lazuria.resolve.recipes-first", "nfc");
        try {
            RecipeList list = list("classic:mod_zipline", "stationapi:nfc");
            List<Object> all = Arrays.asList(list.toArray());
            check(RecipePlan.planChoice(list, all) == all.get(1), "the player's first mod did not win");
        } finally {
            System.clearProperty("lazuria.resolve.recipes-first");
        }
    }

    /**
     * Rule {@code recipes.readers}: a mod walking the list mods read finds the plan's recipe first. A recipe the plan
     * overrules on its own grid and chooses on none is left out; one it chooses elsewhere goes behind the winner.
     */
    public static void testReadersFindThePlansRecipeFirst() {
        RecipeList list = list("stationapi:hauntedsands", "classic:mod_mocreatures", "game");
        List<Object> all = Arrays.asList(list.toArray());
        RecipeReaders readers = new RecipeReaders();
        List<Object> grid = Arrays.asList(all.get(0), all.get(1));
        readers.grid(all.get(0), grid, all.get(1), true, false);
        readers.grid(all.get(1), grid, all.get(1), true, false);
        readers.orderReaders(list, null);
        List<?> seen = RecipePlan.readers(list);
        check(seen.equals(Arrays.asList(all.get(1), all.get(2))), "the overruled recipe is still read: " + seen);
        RecipeList shared = list("stationapi:nfc", "classic:mod_zipline", "game");
        List<Object> two = Arrays.asList(shared.toArray());
        RecipeReaders again = new RecipeReaders();
        again.grid(two.get(1), Arrays.asList(two.get(0), two.get(1)), two.get(1), true, false);
        again.grid(two.get(0), Collections.singletonList(two.get(0)), two.get(0), false, true);
        again.orderReaders(shared, null);
        @SuppressWarnings("unchecked")
        List<Object> moved = (List<Object>) RecipePlan.readers(shared);
        check(moved.equals(Arrays.asList(two.get(1), two.get(0), two.get(2))), "the plan's recipe is not read first: "
                + moved);
        Object added = new Object();
        moved.add(added);
        check(shared.contains(added) && moved.get(moved.size() - 1) == added, "a reader's add misses the game's list");
    }

    /** Rule {@code recipes.smelting}: of the recipes a stack matches, the best-ranked mod's, else the first. */
    public static void testSmeltingChoosesAsTheCraftingGrid() {
        Object[] station = {"stationapi:nfc", "stack"};
        Object[] classic = {"classic:mod_IC2", "id"};
        Object[] game = {"game", "id"};
        Object[] era = {"bridge-1.2.5:mod_IC2", "metadata"};
        check(SmeltingPlan.choose(Arrays.asList(station, classic)) == classic, "StationAPI's stack beat a classic id");
        check(SmeltingPlan.choose(Arrays.asList(station, game)) == station, "the game's id beat StationAPI's stack");
        check(SmeltingPlan.choose(Arrays.asList(era, game)) == era, "the game's id beat Forge's metadata");
        check(SmeltingPlan.choose(Arrays.asList(era, classic)) == classic, "Forge's metadata beat a classic id");
        check(SmeltingPlan.choose(Arrays.asList(station, era)) == station, "Forge's metadata beat StationAPI's stack");
        check(SmeltingPlan.outranks("classic:mod_IC2", "stationapi:nfc") && !SmeltingPlan.outranks("game", "stationapi:nfc")
                && !SmeltingPlan.outranks("stationapi:a", "stationapi:b"), "the ranks are not the crafting grid's");
    }

    /** Rule {@code recipes.classic-smelting}: a classic mod that walks the smelting table finds item ids alone. */
    public static void testAClassicModWalksTheSmeltingTableById() throws Exception {
        java.net.URLClassLoader game = new java.net.URLClassLoader(new java.net.URL[] {
            java.nio.file.Paths.get(lazuria.tests.RunTests.inputs[1]).toUri().toURL()}, null);
        java.lang.reflect.Constructor<?> make = game.loadClass(RecipeGrids.STACK).getConstructor(int.class, int.class, int.class);
        java.util.Map<Object, Object> table = new java.util.HashMap<>();
        table.put(make.newInstance(16, 1, 0), "coal");
        table.put(make.newInstance(4, 1, 2), "cobble of metadata 2");
        table.put("a tag", "by tag");
        table.put(4, "stone");
        java.util.Map<?, ?> seen = ClassicSmelting.smeltingById(table);
        check(seen.keySet().equals(new java.util.HashSet<>(Arrays.asList(16, 4))), "keys " + seen.keySet());
        check(seen.get(4).equals("stone") && seen.get(16).equals("coal"), "recipes " + seen);
    }

    /**
     * Rule {@code recipes.smelting} on the game's item stacks: StationAPI's stack over the game's id, a classic id
     * over StationAPI's stack (which leaves the table), Forge 1.2.5's metadata under a classic id and over the game's.
     */
    public static void testSmeltingPlanAcrossTables() throws Exception {
        java.net.URLClassLoader game = new java.net.URLClassLoader(new java.net.URL[] {
            java.nio.file.Paths.get(lazuria.tests.RunTests.inputs[1]).toUri().toURL()}, null);
        java.lang.reflect.Constructor<?> make = game.loadClass(RecipeGrids.STACK).getConstructor(int.class, int.class, int.class);
        SmeltingTable table = (SmeltingTable) SmeltingPlan.own(new java.util.HashMap<>());
        Object ironOre = make.newInstance(15, 1, 0);
        table.store(15, make.newInstance(265, 1, 0), "game");
        table.store(make.newInstance(15, 1, 0), make.newInstance(266, 1, 0), "stationapi:nfc");
        check(id(SmeltingPlan.result(ironOre)) == 266, "the game's id beat StationAPI's stack");
        table.store(15, make.newInstance(264, 1, 0), "classic:mod_IC2");
        check(id(SmeltingPlan.result(ironOre)) == 264 && table.keys().isEmpty(), "StationAPI's stack beat a classic id");
        SmeltingPlan.metadata(15, 0, make.newInstance(263, 1, 1), "bridge-1.2.5:mod_IC2");
        check(id(SmeltingPlan.result(ironOre)) == 264, "Forge's metadata beat a classic id");
        table.store(4, make.newInstance(1, 1, 0), "game");
        SmeltingPlan.metadata(4, 2, make.newInstance(98, 1, 0), "bridge-1.2.5:mod_Railcraft");
        check(id(SmeltingPlan.result(make.newInstance(4, 1, 2))) == 98 && id(SmeltingPlan.result(make.newInstance(4, 1, 0))) == 1,
                "Forge's metadata did not replace the game's id for its metadata alone");
        SmeltingPlan.metadata(4, 2, null, "bridge-1.2.5:mod_Railcraft");
        check(id(SmeltingPlan.result(make.newInstance(4, 1, 2))) == 1, "a withdrawn recipe still hid the game's");
        table.store(15, make.newInstance(42, 1, 0), "stationapi:nfc");
        check(id(table.get(15)) == 264, "StationAPI's id replaced a classic id");
    }

    private static int id(Object stack) throws ReflectiveOperationException {
        return stack == null ? -1 : stack.getClass().getField("f_59294634").getInt(stack);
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
