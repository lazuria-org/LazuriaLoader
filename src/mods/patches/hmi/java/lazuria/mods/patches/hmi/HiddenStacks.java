package lazuria.mods.patches.hmi;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lazuria.hooks.b173.Access;

/**
 * How Many Items' hidden stacks by item and damage ({@code HmiSubtypesPatch}): its item list compares each stack it
 * makes with every hidden one, thousands by tens of thousands with three packs. It is here and not with the host, whose
 * classes a game alone does not load: the list is made in single player too.
 */
public final class HiddenStacks {
    private static final ArrayList<Object> NONE = new ArrayList<>();
    /** So many damages on end with one name, or none, are no kinds of an item. */
    static final int SAME = 64;
    private static final int HIGHEST_DAMAGE = 32767;
    /** The game's item stack class and its name's method, as the game runs ({@code HmiSubtypesPatch}). */
    static String stack;
    static String name;
    private static java.lang.reflect.Constructor<?> make;
    private static java.lang.reflect.Method key;
    private static List<?> indexed;
    private static int size;
    private static Map<Long, ArrayList<Object>> byKind;

    private HiddenStacks() {
    }

    /**
     * The stacks of {@code hidden} with {@code stack}'s item and damage, in their order. The caller only reads the
     * list. The index is made again for another list or another length: the mod fills the list before it reads it.
     */
    public static synchronized ArrayList<Object> like(ArrayList<?> hidden, Object stack) {
        if (hidden == null) {
            return NONE; // asked before its overlay was made
        }
        if (hidden != indexed || hidden.size() != size) {
            Map<Long, ArrayList<Object>> kinds = new HashMap<>();
            for (Object each : hidden) {
                kinds.computeIfAbsent(kind(each), k -> new ArrayList<>()).add(each);
            }
            byKind = kinds;
            indexed = hidden;
            size = hidden.size();
        }
        ArrayList<Object> same = byKind.get(kind(stack));
        return same == null ? NONE : same;
    }

    /**
     * The last damage that is a kind of its own of the item, by its name: an item whose icon moves with its damage for
     * ever had 32768 entries in the list, all of one name.
     */
    public static int last(int item) {
        String before = "";
        int same = 0;
        for (int damage = 0; damage <= HIGHEST_DAMAGE; damage++) {
            String named = named(item, damage);
            same = named == null || named.isEmpty() || named.equals(before) ? same + 1 : 0;
            before = named;
            if (same == SAME) {
                return damage - SAME;
            }
        }
        return HIGHEST_DAMAGE;
    }

    private static String named(int item, int damage) {
        try {
            if (key == null) {
                Class<?> type = Class.forName(stack, true, HiddenStacks.class.getClassLoader());
                make = type.getConstructor(int.class, int.class, int.class);
                key = type.getMethod(name);
            }
            Object kind = make.newInstance(item, 1, damage);
            String own = Era125Kinds.known ? Era125Kinds.name(kind) : null;
            return own != null ? own : (String) key.invoke(kind);
        } catch (java.lang.reflect.InvocationTargetException refused) {
            return null; // the mod knows no such kind
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("How Many Items' list: " + stack + "." + name, error);
        }
    }

    /** The item list without what is kept out of the game. */
    public static ArrayList<Object> listed(ArrayList<Object> all) {
        all.removeIf(stack -> lazuria.core.KeptOut.contains((Integer) Access.stack_id(stack)));
        return all;
    }

    private static long kind(Object stack) {
        return ((Integer) Access.stack_id(stack)).longValue() << 32 | (Integer) Access.stack_metadata(stack) & 0xFFFFFFFFL;
    }
}
