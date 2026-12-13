package lazuli.loader.adapter.bridge125.api.era;

import net.minecraft.inventory.menu.InventoryMenu;
import net.minecraft.inventory.slot.InventorySlot;
import net.minecraft.item.ItemStack;

/** 1.2.5's {@code Container} members Beta lacks. */
public final class Menus {
    private Menus() {
    }

    /**
     * 1.2.5's {@code mergeItemStack}: moves as much of {@code stack} as fits into the menu's slots
     * {@code from} (inclusive) to {@code to} (exclusive), last slot first when {@code reverse}: first
     * onto stacks of the same item, then into the first empty slot. Returns whether anything moved.
     * Stacks of the same item with different tags do not merge.
     */
    public static boolean moveItem(InventoryMenu menu, ItemStack stack, int from, int to, boolean reverse) {
        boolean moved = false;
        int i = reverse ? to - 1 : from;
        if (stack.isStackable()) {
            while (stack.size > 0 && (reverse ? i >= from : i < to)) {
                InventorySlot slot = (InventorySlot) menu.slots.get(i);
                ItemStack there = slot.getItem();
                if (there != null && there.id == stack.id
                        && (!stack.hasCustomData() || stack.getDamage() == there.getDamage())
                        && ItemStacks.tagsEqual(stack, there)) {
                    int total = there.size + stack.size;
                    if (total <= stack.getMaxSize()) {
                        stack.size = 0;
                        there.size = total;
                        slot.markDirty();
                        moved = true;
                    } else if (there.size < stack.getMaxSize()) {
                        stack.size -= stack.getMaxSize() - there.size;
                        there.size = stack.getMaxSize();
                        slot.markDirty();
                        moved = true;
                    }
                }
                i += reverse ? -1 : 1;
            }
        }
        if (stack.size > 0) {
            for (i = reverse ? to - 1 : from; reverse ? i >= from : i < to; i += reverse ? -1 : 1) {
                InventorySlot slot = (InventorySlot) menu.slots.get(i);
                if (slot.getItem() == null) {
                    slot.setItem(stack.copy());
                    slot.markDirty();
                    stack.size = 0;
                    return true;
                }
            }
        }
        return moved;
    }

    /** {@code super.mergeItemStack}: the same. */
    public static boolean moveItemSuper(InventoryMenu menu, ItemStack stack, int from, int to, boolean reverse) {
        return moveItem(menu, stack, from, to, reverse);
    }
}
