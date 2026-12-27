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

    /** The item list without what is kept out of the game. */
    public static ArrayList<Object> listed(ArrayList<Object> all) {
        all.removeIf(stack -> lazuria.core.KeptOut.contains((Integer) Access.stack_id(stack)));
        return all;
    }

    private static long kind(Object stack) {
        return ((Integer) Access.stack_id(stack)).longValue() << 32 | (Integer) Access.stack_metadata(stack) & 0xFFFFFFFFL;
    }
}
