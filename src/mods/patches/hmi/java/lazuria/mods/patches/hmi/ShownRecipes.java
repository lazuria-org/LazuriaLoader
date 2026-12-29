package lazuria.mods.patches.hmi;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.List;

/** What How Many Items' tabs ask of the 1.2.5 bridge ({@code HmiRecipesPatch}); without it they are as they were. */
public final class ShownRecipes {
    private static final String BRIDGE = "lazuria.mods.bridge125.api.era.recipes.";

    private ShownRecipes() {
    }

    /** Tabs whose fuels are whole. */
    private static final java.util.Set<Object> FUELLED = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());

    /**
     * The crafting table's tab is asked: its recipes are the game's as they are now, not as they were when a Beta mod had the
     * tabs made, before 1.2.5's mods loaded. The tabs of other tables have lists of their own.
     */
    public static void table(Object tab) {
        if (Boolean.TRUE.equals(field(tab, "isVanillaWorkbench"))) {
            find("ShownRecipes", "table", new Class<?>[] {List.class}, field(tab, "recipesComplete"));
        }
    }

    /** The furnace's tab has the recipes for {@code stack}, or those that take it. */
    public static void smelted(Object tab, Object stack, Boolean uses) {
        Object own = field(tab, "recipesComplete");
        find("FurnaceShown", "smelted", new Class<?>[] {Object.class, List.class, Object.class, boolean.class}, own,
                field(tab, "recipes"), stack, uses);
        Object fuels = field(tab, "fuels");
        if (fuels != null && FUELLED.add(tab)) {
            find("FurnaceShown", "fuels", new Class<?>[] {Object.class, List.class}, own, fuels);
        }
    }

    private static Object field(Object tab, String name) {
        for (Class<?> at = tab.getClass(); at != null; at = at.getSuperclass()) {
            try {
                Field field = at.getDeclaredField(name);
                field.setAccessible(true);
                return field.get(tab);
            } catch (NoSuchFieldException above) {
                // a parent's
            } catch (IllegalAccessException error) {
                throw new IllegalStateException(error);
            }
        }
        throw new IllegalStateException("How Many Items' " + tab.getClass().getName() + " has no " + name);
    }

    private static void find(String type, String name, Class<?>[] kinds, Object... args) {
        try {
            Method method = Class.forName(BRIDGE + type, true, ShownRecipes.class.getClassLoader()).getMethod(name, kinds);
            method.invoke(null, args);
        } catch (ClassNotFoundException without) {
            // a pack without 1.2.5 mods
        } catch (InvocationTargetException error) {
            throw new IllegalStateException("How Many Items' recipes: " + error.getCause(), error.getCause());
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
    }
}
