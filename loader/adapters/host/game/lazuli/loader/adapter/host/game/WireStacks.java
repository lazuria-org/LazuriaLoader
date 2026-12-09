package lazuli.loader.adapter.host.game;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.inventory.menu.InventoryMenu;
import net.minecraft.item.ItemStack;

/**
 * Stacks as the original protocol carries them: id, count and damage. A pack may give its item
 * stacks another equality (a jar-mod adding item data compares that data, inverted in the pack this
 * was found in: equal stacks with data compare unequal), and the game's menu code uses it to decide
 * what changed. The official server compares the protocol's three numbers, so the host does too: a
 * guest's click whose expected stack has them is accepted, and a slot is sent only when they change.
 */
final class WireStacks {
    /** The last stack sent per menu window and slot, as id, count and damage. */
    private final Map<Long, Long> sent = new HashMap<>();

    static boolean same(ItemStack a, ItemStack b) {
        return a == null || b == null ? a == b : key(a) == key(b);
    }

    private static long key(ItemStack s) {
        return (long) s.id << 40 | (s.size & 0xFFL) << 32 | s.getMetadata() & 0xFFFFFFFFL;
    }

    /** True when the slot's stack differs from the last one sent for it; records it as sent. */
    boolean changed(InventoryMenu menu, int slot, ItemStack stack) {
        long at = (long) menu.networkId << 32 | slot & 0xFFFFFFFFL;
        Long now = stack == null ? null : Long.valueOf(key(stack));
        boolean known = sent.containsKey(at);
        Long before = sent.put(at, now);
        return !known || (before == null ? now != null : !before.equals(now));
    }

    /** Nothing of this menu counts as sent: the next pass sends each stack it holds. */
    void forget(InventoryMenu menu) {
        for (int i = 0; i < menu.slots.size(); i++) {
            sent.remove((long) menu.networkId << 32 | i & 0xFFFFFFFFL);
        }
    }

    /** A whole window went out: its slots are what was sent. */
    void sentAll(InventoryMenu menu) {
        for (int i = 0; i < menu.slots.size(); i++) {
            ItemStack s = ((net.minecraft.inventory.slot.InventorySlot) menu.slots.get(i)).getItem();
            sent.put((long) menu.networkId << 32 | i & 0xFFFFFFFFL, s == null ? null : Long.valueOf(key(s)));
        }
    }
}
