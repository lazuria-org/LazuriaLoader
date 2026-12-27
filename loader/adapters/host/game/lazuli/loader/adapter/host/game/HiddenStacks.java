package lazuli.loader.adapter.host.game;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.item.ItemStack;

/**
 * How Many Items' hidden stacks by item and damage ({@code HmiSubtypesPatch}): its item list compares each stack it
 * makes with every hidden one, thousands by tens of thousands with three packs.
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
                kinds.computeIfAbsent(kind((ItemStack) each), k -> new ArrayList<>()).add(each);
            }
            byKind = kinds;
            indexed = hidden;
            size = hidden.size();
        }
        ArrayList<Object> same = byKind.get(kind((ItemStack) stack));
        return same == null ? NONE : same;
    }

    private static long kind(ItemStack stack) {
        return (long) stack.id << 32 | stack.getMetadata() & 0xFFFFFFFFL;
    }
}
