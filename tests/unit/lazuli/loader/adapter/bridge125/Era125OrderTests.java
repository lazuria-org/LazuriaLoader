package lazuli.loader.adapter.bridge125;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.TreeMap;

/**
 * The order the 1.2.5 mods start in: Forge 1.2.5's, by each mod's {@code getPriorities()}. The bridge started them
 * in discovery order, so Railcraft registered its creosote cans before Forestry made its bottler's recipe list,
 * and a Forestry bottler took no creosote from a pipe.
 */
public final class Era125OrderTests {
    private Era125OrderTests() {
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private static List<String> order(String[][] mods) throws Exception {
        Class<?> type = Bridge125Tests.client(new TreeMap<>()).loadClass(
                "lazuli.loader.adapter.bridge125.api.ModOrder");
        Method of = type.getDeclaredMethod("of", List.class, List.class);
        of.setAccessible(true);
        List<String> names = new ArrayList<>();
        List<String> priorities = new ArrayList<>();
        for (String[] mod : mods) {
            names.add(mod[0]);
            priorities.add(mod[1]);
        }
        List<String> out = new ArrayList<>();
        for (Object index : (List<?>) of.invoke(null, names, priorities)) {
            out.add(names.get((Integer) index));
        }
        return out;
    }

    /** The original's order for the oracle's mods (its ForgeModLoader-0.log, "Sorted mod list"). */
    public static void testTheModsStartInForgesOrder() throws Exception {
        String bc = "after:mod_BuildCraftCore;";
        List<String> got = order(new String[][] {
            {"mod_LogisticsPipes", bc + "after:mod_BuildCraftTransport"},
            {"mod_Railcraft", bc + "after:mod_Forestry;after:mod_IC2"}, {"mod_ThaumCraft", "after:*"},
            {"mod_BuildCraftCore", ""}, {"mod_BuildCraftBuilders", ""}, {"mod_BuildCraftEnergy", ""},
            {"mod_BuildCraftFactory", ""}, {"mod_BuildCraftTransport", ""}, {"mod_BuildCraftSilicon", ""},
            {"mod_Forestry", "after:mod_IC2;" + bc + "after:mod_BuildCraftEnergy;after:mod_BuildCraftFactory;"
                    + "after:mod_BuildCraftSilicon;after:mod_BuildCraftTransport;after:mod_RedPowerWorld"}});
        check(got.equals(Arrays.asList("mod_BuildCraftCore", "mod_BuildCraftTransport", "mod_LogisticsPipes",
                "mod_BuildCraftEnergy", "mod_BuildCraftFactory", "mod_BuildCraftSilicon", "mod_Forestry",
                "mod_Railcraft", "mod_BuildCraftBuilders", "mod_ThaumCraft")), "Forge's order: " + got);
    }

    /** {@code before:*} first, a required {@code *} and a malformed entry none, a mod without rules where found. */
    public static void testBeforeAllAndMalformedRules() throws Exception {
        List<String> got = order(new String[][] {{"mod_A", ""}, {"mod_B", "before:*"},
            {"mod_C", "required-after:*;sideways:mod_A;after"}, {"mod_D", "before:mod_A"}});
        check(got.equals(Arrays.asList("mod_B", "mod_D", "mod_A", "mod_C")), "the rules: " + got);
    }
}
