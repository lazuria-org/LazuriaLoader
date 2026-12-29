package lazuria.mods.patches.craftingtable;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import lazuria.core.Hooks;

/** What a guest clicks in Crafting Table II, by its recipe: what it makes, and what of. */
public final class CraftingTable {
    static final String CHANNEL = "LazuriaTableII";
    private static final int MOST = 64;
    private static final int OUTSIDE = -999;
    /** The recipe each guest named last, until its click comes. */
    private static final Map<Object, int[]> ASKED = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<Class<?>, Method> MAKES = new ConcurrentHashMap<>();
    private static final Map<String, Field> FIELDS = new ConcurrentHashMap<>();
    private static volatile boolean stale;
    private static String id;
    private static String size;
    private static String damage;

    private CraftingTable() {
    }

    /** The runtime names of a stack's item, its count and its damage. */
    static void names(String ofId, String ofSize, String ofDamage) {
        id = ofId;
        size = ofSize;
        damage = ofDamage;
    }

    /** On the host: the recipe a guest is about to click. */
    static void told(Object player, DataInputStream in) throws IOException {
        int[] recipe = new int[Math.min(MOST, in.readUnsignedByte())];
        for (int i = 0; i < recipe.length; i++) {
            recipe[i] = in.readInt();
        }
        ASKED.put(player, recipe);
    }

    /** A click in the menu, before the menu takes it: a guest's client names the recipe, the host puts it in the slot. */
    public static void click(Object menu, List<?> slots, int slot, Object player, boolean remote) {
        int[] asked = remote ? null : ASKED.remove(player);
        if (slot < 0 || slot >= slots.size() || !slots.get(slot).getClass().getSimpleName().equals(CraftingTableCode.SLOT)) {
            return;
        }
        Object offer = slots.get(slot);
        try {
            if (remote) {
                Object recipe = call(offer, "getIRecipe");
                if (recipe != null) {
                    send(kind(menu, recipe));
                }
            } else if (asked != null) {
                Object recipe = find(menu, asked);
                method(offer.getClass(), "setIRecipe", 1).invoke(offer, recipe);
                Object store = field(menu, "lazuria$offers").get(menu);
                Object made = recipe == null ? null : copy(product(recipe));
                for (Method method : store.getClass().getMethods()) { // setItem(slot, stack)
                    Class<?>[] takes = method.getParameterTypes();
                    if (method.getReturnType() == void.class && takes.length == 2 && takes[0] == int.class
                            && !takes[1].isPrimitive()) {
                        method.invoke(store, slot, made);
                    }
                }
            }
        } catch (InvocationTargetException error) {
            throw new IllegalStateException(error.getCause());
        } catch (ReflectiveOperationException | IOException error) {
            throw new IllegalStateException(error);
        }
    }

    /** Whether the menu leaves a click to its server: in a guest's world, but for one outside the window. */
    public static boolean leaves(boolean remote, int slot) {
        return remote && slot != OUTSIDE;
    }

    private static void send(int[] recipe) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        out.writeByte(recipe.length);
        for (int part : recipe) {
            out.writeInt(part);
        }
        Hooks.fire("hosting.payload-send", CHANNEL, bytes.toByteArray());
    }

    private static Object find(Object menu, int[] asked) throws ReflectiveOperationException {
        for (Object recipe : (List<?>) field(menu, "recipeList").get(menu)) {
            Object made = product(recipe);
            if (made != null && asked.length > 2 && number(made, id) == asked[0] && number(made, size) == asked[1]
                    && Arrays.equals(kind(menu, recipe), asked)) {
                return recipe;
            }
        }
        return null;
    }

    /** What the recipe makes (item, count, damage), then the item and damage of each thing it asks; an empty place is -1. */
    private static int[] kind(Object menu, Object recipe) throws ReflectiveOperationException {
        Object[] asks = (Object[]) method(menu.getClass(), "getRecipeIngredients", 1).invoke(menu, recipe);
        int[] out = new int[3 + (asks == null ? 0 : 2 * asks.length)];
        Object made = product(recipe);
        if (made == null || out.length > MOST) {
            return new int[0];
        }
        out[0] = number(made, id);
        out[1] = number(made, size);
        out[2] = (Integer) call(made, damage);
        for (int i = 0; 3 + 2 * i < out.length; i++) {
            out[3 + 2 * i] = asks[i] == null ? -1 : number(asks[i], id);
            out[4 + 2 * i] = asks[i] == null ? -1 : (Integer) call(asks[i], damage);
        }
        return out;
    }

    /** What the recipe makes, its own stack: its one question without an argument that is answered with a stack. */
    private static Object product(Object recipe) throws ReflectiveOperationException {
        Method answer = MAKES.get(recipe.getClass());
        if (answer == null) {
            for (Method method : recipe.getClass().getMethods()) {
                answer = method.getParameterCount() == 0 && stack(method.getReturnType()) ? method : answer;
            }
            if (answer == null) {
                throw new NoSuchMethodException("what a " + recipe.getClass().getName() + " makes");
            }
            answer.setAccessible(true);
            MAKES.put(recipe.getClass(), answer);
        }
        return answer.invoke(recipe);
    }

    private static boolean stack(Class<?> type) {
        try {
            return !type.isPrimitive() && type.getDeclaredField(size).getType() == int.class
                    && type.getDeclaredField(id).getType() == int.class;
        } catch (NoSuchFieldException none) {
            return false;
        }
    }

    private static Object copy(Object stack) throws ReflectiveOperationException {
        for (Method method : stack.getClass().getMethods()) {
            if (method.getParameterCount() == 0 && method.getReturnType() == stack.getClass()) {
                return method.invoke(stack);
            }
        }
        throw new NoSuchMethodException("a copy of a stack");
    }

    /** On a guest's client: the host's list changed, so the guest's things did. */
    public static void stale() {
        stale = true;
    }

    /** Before a frame of the screen: a guest's client lists its offers anew when its things changed. */
    public static void drawn(Object menu, float rolled) {
        if (stale) {
            stale = false;
            try {
                call(menu, "populateSlotsWithRecipes");
                menu.getClass().getMethod("updateVisibleSlots", float.class).invoke(menu, rolled);
            } catch (ReflectiveOperationException error) {
                throw new IllegalStateException(error);
            }
        }
    }

    private static int number(Object of, String name) throws ReflectiveOperationException {
        return field(of, name).getInt(of);
    }

    private static Field field(Object of, String name) throws ReflectiveOperationException {
        String key = of.getClass().getName() + ' ' + name;
        Field field = FIELDS.get(key);
        if (field == null) {
            field = of.getClass().getDeclaredField(name);
            field.setAccessible(true);
            FIELDS.put(key, field);
        }
        return field;
    }

    private static Object call(Object of, String name) throws ReflectiveOperationException {
        return method(of.getClass(), name, 0).invoke(of);
    }

    private static Method method(Class<?> type, String name, int takes) throws NoSuchMethodException {
        for (Class<?> at = type; at != null; at = at.getSuperclass()) {
            for (Method method : at.getDeclaredMethods()) {
                if (method.getName().equals(name) && method.getParameterCount() == takes) {
                    method.setAccessible(true);
                    return method;
                }
            }
        }
        throw new NoSuchMethodException(type.getName() + "." + name);
    }
}
