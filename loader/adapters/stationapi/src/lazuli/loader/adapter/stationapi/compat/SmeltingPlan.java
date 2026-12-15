package lazuli.loader.adapter.stationapi.compat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The smelting half of the recipe plan (loader/docs/RESOLVER.md, "Recipes"). The game keeps one smelting recipe
 * per input item, and a later store replaces an earlier one. A mod replacing the game's recipe is allowed and
 * named; of two mods of different ecosystems, the higher-ranked one's recipe stays whichever stores last; two
 * mods of one ecosystem keep the game's rule, the last one stays. The furnace reads the table, so it follows.
 */
public final class SmeltingPlan {
    private static final Map<Integer, String> OWNERS = new HashMap<>();
    private static final Map<Integer, int[]> OUTPUTS = new HashMap<>();
    /** Each conflict: input, the owner held, its output, the new owner, its output, whether it stored, reason. */
    private static final List<Object[]> CONFLICTS = new ArrayList<>();

    private SmeltingPlan() {
    }

    /** Called before the smelting manager stores {@code output} for item {@code input}: whether it stores it. */
    public static synchronized boolean keepSmelting(Object manager, int input, Object output) {
        String owner = RecipeOwners.current();
        String held = OWNERS.get(input);
        int[] made = describe(output);
        boolean store = held == null || owner.equals(RecipeOwners.GAME) || held.equals(RecipeOwners.GAME)
                || RecipeOwners.ecosystem(held).equals(RecipeOwners.ecosystem(owner))
                || RecipeOwners.rank(owner) <= RecipeOwners.rank(held);
        if (held != null && !java.util.Arrays.equals(made, OUTPUTS.get(input)) && !held.equals(owner)) {
            String reason = held.equals(RecipeOwners.GAME) ? "a mod replaces the game's recipe"
                    : RecipeOwners.ecosystem(held).equals(RecipeOwners.ecosystem(owner)) ? "the last stays, as alone"
                    : "a mod of " + RecipeOwners.ecosystem(store ? owner : held) + " ranks first";
            CONFLICTS.add(new Object[] {input, held, OUTPUTS.get(input), owner, made, store, reason});
        }
        if (store) {
            OWNERS.put(input, owner);
            OUTPUTS.put(input, made);
        }
        return store;
    }

    /** The smelting findings so far, each item by its name ({@link RecipeGrids#name}). */
    static synchronized List<String> lines(RecipeGrids grids) {
        List<String> out = new ArrayList<>();
        for (Object[] c : CONFLICTS) {
            String held = c[1] + " " + text((int[]) c[2], grids);
            String made = c[3] + " " + text((int[]) c[4], grids);
            out.add("smelting.conflict " + grids.name((Integer) c[0]) + ": " + held + " | " + made + " -> "
                    + ((Boolean) c[5] ? made : held) + " (" + c[6] + ")");
        }
        return out;
    }

    private static String text(int[] stack, RecipeGrids grids) {
        return grids.name(stack[0]) + ":" + stack[1] + "x" + stack[2];
    }

    private static int[] describe(Object stack) {
        try {
            Class<?> type = stack.getClass();
            java.lang.reflect.Field metadata = type.getDeclaredField("f_28304574");
            metadata.setAccessible(true);
            return new int[] {type.getField("f_59294634").getInt(stack), metadata.getInt(stack),
                type.getField("f_60602012").getInt(stack)};
        } catch (ReflectiveOperationException | RuntimeException error) {
            return new int[] {-1, 0, 0};
        }
    }
}
