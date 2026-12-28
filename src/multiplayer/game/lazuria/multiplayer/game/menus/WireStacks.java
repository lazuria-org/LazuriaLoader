package lazuria.multiplayer.game.menus;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.inventory.menu.InventoryMenu;
import net.minecraft.item.ItemStack;

/**
 * Stacks as the original protocol carries them: id, count and damage. A pack may give its item
 * stacks another equality (a jar-mod adding item data compares that data, inverted in the pack this
 * was found in: equal stacks with data compare unequal), and the game's menu code uses it to decide
 * what changed. The official server compares the protocol's three numbers, so the host does too: a
 * guest's click whose expected stack has them is accepted, and a slot is sent only when they change, or the data the
 * stack carries beside them does (rule {@code menus.stack-data}).
 */
public final class WireStacks {
    /** The last stack sent per menu window and slot: id, count and damage, then the hash of the data it carries. */
    private final Map<Long, List<Long>> sent = new HashMap<>();

    static boolean same(ItemStack a, ItemStack b) {
        return a == null || b == null ? a == b : key(a) == key(b);
    }

    private static long key(ItemStack s) {
        return (long) s.id << 40 | (s.size & 0xFFL) << 32 | s.getMetadata() & 0xFFFFFFFFL;
    }

    /** True when the slot's stack differs from the last one sent for it; records it as sent. */
    public boolean changed(InventoryMenu menu, int slot, ItemStack stack) {
        long at = (long) menu.networkId << 32 | slot & 0xFFFFFFFFL;
        List<Long> now = stack == null ? null : Arrays.asList(key(stack),
                (long) Arrays.hashCode(StackData.of(stack)));
        boolean known = sent.containsKey(at);
        List<Long> before = sent.put(at, now);
        return !known || (before == null ? now != null : !before.equals(now));
    }

    /** The item last sent for the slot, 0 for none. */
    public int item(InventoryMenu menu, int slot) {
        List<Long> before = sent.get((long) menu.networkId << 32 | slot & 0xFFFFFFFFL);
        return before == null ? 0 : (int) (before.get(0) >> 40);
    }

    /** Whether the slot holds what was last sent for it but for the data the stack carries. */
    public boolean dataAlone(InventoryMenu menu, int slot, ItemStack stack) {
        List<Long> before = sent.get((long) menu.networkId << 32 | slot & 0xFFFFFFFFL);
        return stack != null && before != null && before.get(0) == key(stack)
                && before.get(1) != Arrays.hashCode(StackData.of(stack));
    }

    /** Nothing of this menu counts as sent: the next pass sends each stack it holds. */
    void forget(InventoryMenu menu) {
        for (int i = 0; i < menu.slots.size(); i++) {
            sent.remove((long) menu.networkId << 32 | i & 0xFFFFFFFFL);
        }
    }
}
