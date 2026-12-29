package lazuria.mods.stationapi.compat.recipes;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * The smelting half of the recipe plan (docs/resolver/recipes.md, "Recipes"). A furnace's input can have recipes in
 * three tables: the game's by item id (where ModLoader's, Forge's and the 1.2.5 bridge's {@code addSmelting(id, ...)}
 * store), StationAPI's by stack or tag (in the same table, {@link SmeltingTable}) and Forge 1.2.5's by item id and
 * metadata (the bridge's, {@link #metadata}). Each recipe has an owner. Of the recipes a stack matches, a mod's
 * whose ecosystem ranks below another matching mod's leaves, and the first left wins in the order each ecosystem's
 * furnace looks alone: StationAPI's keys, then the metadata recipe, then the recipe by item id. A store that a
 * higher-ranked ecosystem's mod overrules for the same item (an id over an id, a stack over an id, an id over a
 * stack) is not kept; over the game's or its own ecosystem's it replaces as alone.
 */
public final class SmeltingPlan {
    private static volatile SmeltingTable table;
    /** Forge 1.2.5's recipes by {@code <id>:<metadata>}: owner, output. */
    private static final Map<String, Object[]> METADATA = new TreeMap<>();
    /** Each overruled or replacing store: input, the owner held, its output, the new owner, its output, stored, reason. */
    private static final List<Object[]> CONFLICTS = new ArrayList<>();
    private static volatile Method isIn;

    private SmeltingPlan() {
    }

    /** The smelting manager's new table, as the plan's. */
    public static Map<?, ?> own(Map<?, ?> recipes) {
        if (!(recipes instanceof SmeltingTable)) {
            table = new SmeltingTable(recipes);
        }
        return table;
    }

    /** Asked before the table stores {@code output} under {@code key}: whether it stores it. */
    static synchronized boolean keepSmelting(SmeltingTable recipes, Object key, Object output, String owner) {
        boolean byId = key instanceof Integer;
        if (!byId && !isStack(key)) {
            return true; // a tag: asked for each stack the furnace cooks ({@link #result})
        }
        int[] input = byId ? new int[] {(Integer) key, -1} : describe(key);
        String held = recipes.containsKey(input[0]) ? recipes.owner(input[0]) : null;
        boolean store = held == null || !outranks(held, owner) || same(output, recipes.get(input[0]));
        if (held != null && !held.equals(owner) && (byId || !store) && !same(output, recipes.get(input[0]))) {
            String reason = held.equals(RecipeOwners.GAME) ? "a mod replaces the game's recipe"
                    : RecipeOwners.ecosystem(held).equals(RecipeOwners.ecosystem(owner)) ? "the last stays, as alone"
                    : "a mod of " + RecipeOwners.ecosystem(store ? owner : held) + " ranks first";
            CONFLICTS.add(new Object[] {input, held, describe(recipes.get(input[0])), owner, describe(output), store, reason});
        }
        if (store && byId) {
            for (Object stack : new ArrayList<>(recipes.keySet())) {
                if (isStack(stack) && describe(stack)[0] == input[0] && outranks(owner, recipes.owner(stack))
                        && !same(output, recipes.get(stack))) {
                    CONFLICTS.add(new Object[] {describe(stack), recipes.owner(stack), describe(recipes.get(stack)),
                        owner, describe(output), true, "a mod of " + RecipeOwners.ecosystem(owner) + " ranks first"});
                    recipes.overrule(stack);
                }
            }
        }
        return store;
    }

    /** Forge 1.2.5's {@code addSmelting(id, metadata, result)}, as the bridge stores it. */
    public static void metadata(int id, int metadata, Object output) {
        metadata(id, metadata, output, RecipeOwners.current());
    }

    public static synchronized void metadata(int id, int metadata, Object output, String owner) {
        String key = id + ":" + metadata;
        if (output == null) {
            METADATA.remove(key);
        } else {
            METADATA.put(key, new Object[] {owner, output});
        }
    }

    /** The plan's smelting result for a stack: what the furnace, StationAPI's lookup and Forge's give. */
    public static Object result(Object stack) {
        Object[] chosen = stack == null ? null : choose(candidates(stack));
        return chosen == null ? null : chosen[1];
    }

    /** The furnace's read of the result of item {@code id}: the plan's result for the stack it cooks. */
    public static Object cooking(Object manager, int id, Object furnace) {
        try {
            Class<?> type = furnace.getClass();
            while (!type.getName().replace('.', '/').equals(RecipeSites.FURNACE) && type.getSuperclass() != null) {
                type = type.getSuperclass();
            }
            Field slots = type.getDeclaredField("f_89437479");
            slots.setAccessible(true);
            Object input = ((Object[]) slots.get(furnace))[0];
            if (input != null && describe(input)[0] == id) {
                return result(input);
            }
            return manager.getClass().getMethod("m_22042144", int.class).invoke(manager, id);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("recipes.smelting: the furnace's input unreadable: " + error, error);
        }
    }

    /** The recipes a stack matches, in the order each ecosystem's furnace looks: owner, output. */
    static List<Object[]> candidates(Object stack) {
        int[] input = describe(stack);
        List<Object[]> out = new ArrayList<>();
        SmeltingTable recipes = table;
        if (recipes != null) {
            for (Object key : recipes.keys()) {
                if (isStack(key) ? Arrays.equals(Arrays.copyOf(describe(key), 2), Arrays.copyOf(input, 2)) : inTag(stack, key)) {
                    out.add(new Object[] {recipes.owner(key), recipes.get(key)});
                }
            }
        }
        Object[] byMetadata = METADATA.get(input[0] + ":" + input[1]);
        if (byMetadata != null) {
            out.add(byMetadata);
        }
        if (recipes != null && recipes.containsKey(input[0])) {
            out.add(new Object[] {recipes.owner(input[0]), recipes.get(input[0])});
        }
        return out;
    }

    /** Of the candidates, the first that is the game's or of the best-ranked mod's ecosystem. */
    public static Object[] choose(List<Object[]> candidates) {
        int best = Integer.MAX_VALUE;
        for (Object[] c : candidates) {
            if (!c[0].equals(RecipeOwners.GAME)) {
                best = Math.min(best, RecipeOwners.rank((String) c[0]));
            }
        }
        for (Object[] c : candidates) {
            if (c[0].equals(RecipeOwners.GAME) || RecipeOwners.rank((String) c[0]) == best) {
                return c;
            }
        }
        return null;
    }

    /** The smelting findings, each item by its name ({@link RecipeGrids#name}). */
    static synchronized List<String> lines(RecipeGrids grids) {
        List<String> out = new ArrayList<>();
        for (Object[] c : CONFLICTS) {
            String held = c[1] + " " + text((int[]) c[2], grids);
            String made = c[3] + " " + text((int[]) c[4], grids);
            out.add("smelting.conflict " + input((int[]) c[0], grids) + ": " + held + " | " + made + " -> "
                    + ((Boolean) c[5] ? made : held) + " (" + c[6] + ")");
        }
        out.addAll(SmeltingExamples.lines(grids, inputs()));
        return out;
    }

    /** Each input a recipe names, as {@code {id, metadata}}: by id (metadata 0), by stack, by metadata. */
    private static List<int[]> inputs() {
        TreeSet<String> keys = new TreeSet<>(METADATA.keySet());
        SmeltingTable recipes = table;
        for (Object key : recipes == null ? new ArrayList<>() : new ArrayList<>(recipes.keySet())) {
            if (key instanceof Integer || isStack(key)) {
                keys.add(key instanceof Integer ? key + ":0" : describe(key)[0] + ":" + describe(key)[1]);
            }
        }
        List<int[]> out = new ArrayList<>();
        for (String key : keys) {
            out.add(new int[] {Integer.parseInt(key.split(":")[0]), Integer.parseInt(key.split(":")[1])});
        }
        return out;
    }

    /** Whether {@code first} is a mod of another ecosystem that ranks before {@code then}'s. */
    public static boolean outranks(String first, String then) {
        return !first.equals(RecipeOwners.GAME) && !then.equals(RecipeOwners.GAME)
                && !RecipeOwners.ecosystem(first).equals(RecipeOwners.ecosystem(then))
                && RecipeOwners.rank(first) < RecipeOwners.rank(then);
    }

    static String input(int[] input, RecipeGrids grids) {
        return grids.name(input[0]) + (input[1] < 0 ? "" : ":" + input[1]);
    }

    static String text(int[] stack, RecipeGrids grids) {
        return stack == null ? "nothing" : grids.name(stack[0]) + ":" + stack[1] + "x" + stack[2];
    }

    static boolean same(Object a, Object b) {
        return Arrays.equals(describe(a), describe(b));
    }

    static boolean isStack(Object key) {
        return key != null && key.getClass().getName().equals(RecipeGrids.STACK);
    }

    private static boolean inTag(Object stack, Object tag) {
        try {
            Method method = isIn;
            if (method == null) {
                for (Method each : stack.getClass().getMethods()) {
                    if (each.getName().equals("isIn") && each.getParameterCount() == 1
                            && each.getParameterTypes()[0].isInstance(tag)) {
                        method = each;
                    }
                }
                isIn = method;
            }
            return method != null && method.getParameterTypes()[0].isInstance(tag) && (Boolean) method.invoke(stack, tag);
        } catch (ReflectiveOperationException | RuntimeException error) {
            return false;
        }
    }

    /** A stack as {@code {id, metadata, count}}; null for none. */
    static int[] describe(Object stack) {
        if (stack == null) {
            return null;
        }
        try {
            Class<?> type = stack.getClass();
            Field metadata = type.getDeclaredField("f_28304574");
            metadata.setAccessible(true);
            return new int[] {type.getField("f_59294634").getInt(stack), metadata.getInt(stack),
                type.getField("f_60602012").getInt(stack)};
        } catch (ReflectiveOperationException | RuntimeException error) {
            return new int[] {-1, 0, 0};
        }
    }
}
