package lazuria.mods.stationapi.compat.recipes;

import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.List;

/**
 * The crafting grids of the recipe plan (docs/resolver/recipes.md, "Recipes"), read through the game's names by
 * reflection: a recipe's example grid (each ingredient in its place, a shapeless recipe's in a row; an ingredient
 * of any metadata as metadata 0, an ore name's or a list's first item), whether a recipe matches a grid, its output,
 * and an item's name (StationAPI's registry name when it has one, so host and guest name it alike).
 */
public final class RecipeGrids {
    static final String INVENTORY = "net.minecraft.unmapped.C_11727459";
    public static final String STACK = "net.minecraft.unmapped.C_88708284";
    static final String RECIPE = "net.minecraft.unmapped.C_30892219";
    private final ClassLoader loader;
    private final Class<?> stack;
    private final Method matches;
    private final Method result;
    private final Field items;
    private final Field id;
    private final Field metadata;
    private final Field size;

    RecipeGrids(ClassLoader loader) throws ReflectiveOperationException {
        this.loader = loader;
        stack = Class.forName(STACK, false, loader);
        Class<?> recipe = Class.forName(RECIPE, false, loader);
        Class<?> inventory = Class.forName(INVENTORY, false, loader);
        matches = recipe.getMethod("m_52363298", inventory);
        result = recipe.getMethod("m_10985002", inventory);
        items = inventory.getDeclaredField("f_82775355");
        items.setAccessible(true);
        id = stack.getField("f_59294634");
        metadata = stack.getDeclaredField("f_28304574");
        metadata.setAccessible(true);
        size = stack.getField("f_60602012");
    }

    /** An empty 3x3 grid with no menu: the plan only reads it. */
    Object grid() throws ReflectiveOperationException {
        return Class.forName(INVENTORY, false, loader).getConstructors()[0].newInstance(null, 3, 3);
    }

    /** The recipe's example grid, or null when its ingredients are not ones the plan can place. */
    Object example(Object recipe) throws ReflectiveOperationException {
        Integer width = number(recipe, "width", "f_28520497");
        Integer height = number(recipe, "height", "f_39868388");
        Object[] cells = cells(recipe);
        if (cells == null || cells.length == 0 || cells.length > 9) {
            return null;
        }
        Object grid = grid();
        Object[] slots = (Object[]) items.get(grid);
        boolean shaped = width != null && height != null && width * height == cells.length && width <= 3 && height <= 3;
        for (int i = 0; i < cells.length; i++) {
            Object item = item(cells[i]);
            if (item == UNKNOWN) {
                return null;
            }
            slots[shaped ? (i / width) * 3 + i % width : i] = item;
        }
        return grid;
    }

    /** A stack of one of item {@code id} and {@code metadata}, made with the game's constructor; null if it cannot be. */
    Object stack(int number, int damage) {
        try {
            return stack.getConstructor(int.class, int.class, int.class).newInstance(number, 1, damage);
        } catch (ReflectiveOperationException | RuntimeException error) {
            return null;
        }
    }

    /** The item numbers a grid holds. */
    java.util.Set<Integer> ids(Object grid) throws IllegalAccessException {
        java.util.Set<Integer> out = new java.util.TreeSet<>();
        for (Object slot : (Object[]) items.get(grid)) {
            if (slot != null) {
                out.add(id.getInt(slot));
            }
        }
        return out;
    }

    boolean matches(Object recipe, Object grid) {
        try {
            return (Boolean) matches.invoke(recipe, grid);
        } catch (ReflectiveOperationException | RuntimeException error) {
            return false;
        }
    }

    /** The output a recipe gives for the grid (its own output with no grid), as {@code <name>:<metadata>x<count>}. */
    String output(Object recipe, Object grid) {
        try {
            Object out = grid == null ? recipe.getClass().getMethod("m_66362834").invoke(recipe) : result.invoke(recipe, grid);
            return out == null ? "nothing" : name(id.getInt(out)) + ":" + metadata.getInt(out) + "x" + size.getInt(out);
        } catch (ReflectiveOperationException | RuntimeException error) {
            return "error";
        }
    }

    /** An item's StationAPI registry name, else its number. */
    String name(int number) {
        try {
            Class<?> registry = Class.forName("net.modificationstation.stationapi.api.registry.ItemRegistry", true, loader);
            Object items = registry.getField("INSTANCE").get(null);
            Object item = Class.forName("net.minecraft.unmapped.C_98888256", false, loader).getField("f_38445253")
                    .get(null);
            Object found = Array.get(item, number);
            Object name = found == null ? null : registry.getMethod("getId", Object.class).invoke(items, found);
            return name == null ? String.valueOf(number) : name.toString();
        } catch (ReflectiveOperationException | RuntimeException error) {
            return String.valueOf(number);
        }
    }

    private static final Object UNKNOWN = new Object();

    /** A placeable stack for one ingredient: null for an empty cell, {@link #UNKNOWN} for one the plan cannot read. */
    private Object item(Object cell) throws ReflectiveOperationException {
        if (cell == null) {
            return null;
        }
        if (stack.isInstance(cell)) {
            Object copy = stack.getMethod("m_73216943").invoke(cell);
            if (metadata.getInt(copy) < 0) {
                metadata.setInt(copy, 0);
            }
            return copy;
        }
        if (cell instanceof List) {
            return ((List<?>) cell).isEmpty() ? UNKNOWN : item(((List<?>) cell).get(0));
        }
        if (cell.getClass().getName().startsWith("com.mojang.datafixers.util.Either")) {
            // StationAPI's ingredient: an item stack on the right, a tag on the left the plan does not expand
            Class<?> either = Class.forName("com.mojang.datafixers.util.Either", false, cell.getClass().getClassLoader());
            java.util.Optional<?> right = (java.util.Optional<?>) either.getMethod("right").invoke(cell);
            return right.isPresent() ? item(right.get()) : UNKNOWN;
        }
        return UNKNOWN;
    }

    /** The recipe's ingredient cells: its first array or list of ingredients. */
    private static Object[] cells(Object recipe) throws IllegalAccessException {
        for (Class<?> type = recipe.getClass(); type != null && type != Object.class; type = type.getSuperclass()) {
            for (Field field : type.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers())) {
                    continue;
                }
                boolean array = field.getType().isArray() && !field.getType().getComponentType().isPrimitive();
                if (array || List.class.isAssignableFrom(field.getType())) {
                    field.setAccessible(true);
                    Object value = field.get(recipe);
                    return array ? (Object[]) value : value == null ? null : ((List<?>) value).toArray();
                }
            }
        }
        return null;
    }

    private static Integer number(Object recipe, String named, String intermediary) {
        for (Class<?> type = recipe.getClass(); type != null && type != Object.class; type = type.getSuperclass()) {
            for (Field field : type.getDeclaredFields()) {
                if (field.getType() == int.class && (field.getName().equals(named) || field.getName().equals(intermediary))) {
                    try {
                        field.setAccessible(true);
                        return field.getInt(recipe);
                    } catch (ReflectiveOperationException | RuntimeException error) {
                        return null;
                    }
                }
            }
        }
        return null;
    }
}
