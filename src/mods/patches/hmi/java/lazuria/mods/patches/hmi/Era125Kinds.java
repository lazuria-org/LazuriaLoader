package lazuria.mods.patches.hmi;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToLongFunction;
import lazuria.core.Hooks;
import lazuria.hooks.b173.Access;

/** What the 1.2.5 bridge knows of a stack for How Many Items ({@link HmiNamesPatch}): its own name, and every kind there is. */
public final class Era125Kinds {
    private static final String ERA = "lazuria.mods.bridge125.api.era.";
    /** Whether 1.2.5 mods play here: found as the first stack is noted, before anything else is asked. */
    static boolean known;
    private static Method name;
    private static Object noted;
    private static List<?> done;

    private Era125Kinds() {
    }

    /** The stack whose key is translated next. */
    public static void noted(Object stack) {
        if (noted == null) {
            known = Hooks.gameLoader().getResource((ERA + "Tooltips").replace('.', '/') + ".class") != null;
        }
        noted = stack;
    }

    /** The name its item gives the stack, or the key's translation. */
    public static String named(String translated) {
        String own = known ? name(noted) : null;
        return own == null ? translated : own;
    }

    /** The name a 1.2.5 item gives the stack itself; null when it gives none. */
    static String name(Object stack) {
        try {
            if (name == null) {
                Class<?> type = Class.forName(ERA + "Tooltips", true, Hooks.gameLoader());
                for (Method each : type.getMethods()) {
                    name = each.getName().equals("ownName") ? each : name;
                }
            }
            String own = (String) name.invoke(null, stack);
            return own == null || own.trim().isEmpty() ? null : own.trim();
        } catch (InvocationTargetException refused) {
            return null; // the item knows no such kind
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("How Many Items' names: " + ERA + "Tooltips", error);
        }
    }

    /** The list with each kind 1.2.5 mods show a creative player: How Many Items stops at the first gap in the damages. */
    public static ArrayList<Object> listed(ArrayList<Object> all) {
        if (!known || all == null || all == done) {
            return all;
        }
        done = all;
        try {
            List<?> kinds = (List<?>) Class.forName(ERA + "Creative", true, Hooks.gameLoader()).getMethod("kinds").invoke(null);
            insert(all, kinds, hidden(), Era125Kinds::kind);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("How Many Items' list: " + ERA + "Creative", error);
        }
        return all;
    }

    @SuppressWarnings("unchecked")
    private static List<Object> hidden() throws ReflectiveOperationException {
        List<Object> hidden = (List<Object>) Class.forName("hmi.GuiOverlay", true, Hooks.gameLoader()).getField("hiddenItems").get(null);
        return hidden == null ? new ArrayList<>() : hidden;
    }

    /**
     * Each kind the list lacks goes in before the first of a greater number, and one it has is taken from the mods, with
     * the data they give it. A hidden one is the hidden stack itself, by which How Many Items knows it.
     */
    static void insert(List<Object> all, List<?> kinds, List<Object> hidden, ToLongFunction<Object> kind) {
        List<Long> order = new ArrayList<>();
        all.forEach(stack -> order.add(kind.applyAsLong(stack)));
        Map<Long, Object> kept = new HashMap<>();
        hidden.forEach(stack -> kept.putIfAbsent(kind.applyAsLong(stack), stack));
        for (Object stack : kinds) {
            long number = kind.applyAsLong(stack);
            Object shown = kept.getOrDefault(number, stack);
            int at = order.indexOf(number);
            if (at >= 0) {
                all.set(at, shown);
                continue;
            }
            for (at = 0; at < order.size() && order.get(at) < number;) {
                at++;
            }
            order.add(at, number);
            all.add(at, shown);
        }
    }

    static long kind(Object stack) {
        return ((Integer) Access.stack_id(stack)).longValue() << 32 | (Integer) Access.stack_metadata(stack) & 0xFFFFFFFFL;
    }
}
