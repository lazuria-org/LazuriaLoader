package lazuria.mods.bridge125.api.era;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import lazuria.mods.bridge125.api.forge.ISidedInventory;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;

/**
 * 1.2.5's {@code IInventory.openChest()} and {@code closeChest()}, which Beta's inventory interface
 * lacks. A mod's inventory keeps them under their Calamus intermediary names (the bridge renames a
 * mod's override of a 1.2.5 member to the member's intermediary name when Beta has none), and is
 * called by that name; Beta's own inventories have nothing to do there (the only vanilla 1.2.5 use,
 * the chest lid, is not in Beta).
 */
public final class Inventories {
    /** Calamus gen2 names of 1.2.5's {@code openChest()V} and {@code closeChest()V}. */
    private static final String OPEN = "m_92895068";
    private static final String CLOSE = "m_95363151";
    /** Calamus gen2 name of 1.2.5's {@code getStackInSlotOnClosing(I)}. */
    private static final String TAKE_QUIETLY = "m_75956400";

    private Inventories() {
    }

    /** A neighbour can reserve slots even when its menu shows them all. */
    public static ItemStack exposed(Inventory inventory, int slot, int side) {
        return available(inventory, slot, side) ? inventory.getItem(slot) : null;
    }

    private static boolean available(Inventory inventory, int slot, int side) {
        int size = inventory.getSize();
        if (slot < 0 || slot >= size) {
            return false;
        }
        if (inventory instanceof ISidedInventory) {
            ISidedInventory sided = (ISidedInventory) inventory;
            int start = sided.getStartInventorySide(side);
            int count = sided.getSizeInventorySide(side);
            if (start < 0 || slot < start || slot - start >= count || count > size - start) {
                return false;
            }
        }
        return true;
    }

    /** Farms supply horizontal neighbours. A one-slot filter may take only one item from a harvest. */
    public static void storeOutput(BlockEntity farm, Inventory inventory, ItemStack[] outputs, int index) {
        ItemStack stock = outputs[index];
        if (stock == null || inventory == null) {
            return;
        }
        int side = 0;
        if (inventory instanceof ISidedInventory) {
            if (!(inventory instanceof BlockEntity) || farm == null) {
                return;
            }
            BlockEntity next = (BlockEntity) inventory;
            side = next.x < farm.x ? 5 : next.x > farm.x ? 4 : next.z < farm.z ? 3 : 2;
        }
        int limit = limit(stock, inventory);
        for (int i = 0; stock.size > 0 && limit > 0 && i < inventory.getSize(); i++) {
            if (!available(inventory, i, side)) {
                continue;
            }
            ItemStack here = inventory.getItem(i);
            if (here != null && (here.size < 0 || here.size >= limit || !ItemStacks.sameContents(here, stock))) {
                continue;
            }
            int before = here == null ? 0 : here.size;
            ItemStack offered = stock.copy();
            offered.size = before + Math.min(stock.size, limit - before);
            int expected = offered.size;
            inventory.setItem(i, offered);
            ItemStack kept = inventory.getItem(i);
            if (kept != null && kept.size > before && ItemStacks.sameContents(stock, kept)) {
                stock.size -= Math.min(expected, kept.size) - before;
                inventory.markDirty();
            }
        }
        if (stock.size == 0) {
            outputs[index] = null;
        }
    }

    /** An inventory can trim even a legal stack when the receiving slot holds less. */
    public static int limit(ItemStack stack, Inventory inventory) {
        return Math.min(stack.getMaxSize(), inventory.getMaxStackSize());
    }

    /** A filter may match many variants. A packet of items can carry only the first one's data. */
    public static int collect(Inventory source, int slot, int wanted, ItemStack first) {
        ItemStack next = source.getItem(slot);
        if (next == null || !ItemStacks.sameContents(first, next)) {
            return 0;
        }
        int amount = Math.min(wanted, first.getMaxSize() - first.size);
        if (amount <= 0) {
            return 0;
        }
        ItemStack taken = source.removeItem(slot, amount);
        return taken == null ? 0 : taken.size;
    }

    /** Only a complete batch can be charged to a source that offers one indivisible result. */
    public static boolean fits(ItemStack batch, Inventory inventory, int side, boolean special) {
        if (batch == null || inventory == null || batch.size <= 0) {
            return false;
        }
        if (batch.size == 1) {
            return true;
        }
        if (special) {
            return false; // a yes to one item gives no promise about the rest
        }
        int left = batch.size;
        int size = inventory.getSize();
        int first = 0;
        int count = size;
        if (inventory instanceof ISidedInventory) {
            ISidedInventory sided = (ISidedInventory) inventory;
            first = sided.getStartInventorySide(side);
            count = sided.getSizeInventorySide(side);
        }
        if (first < 0 || first > size || count <= 0 || count > size - first) {
            return false;
        }
        int max = limit(batch, inventory);
        if (max <= 0 || left > batch.getMaxSize()) {
            return false;
        }
        for (int slot = first; slot < first + count; slot++) {
            ItemStack there = inventory.getItem(slot);
            if (there == null) {
                left -= max;
            } else if (there.size >= 0 && ItemStacks.sameContents(there, batch)) {
                left -= Math.max(0, max - there.size);
            }
            if (left <= 0) {
                return true;
            }
        }
        return false;
    }

    public static void onOpen(Inventory inventory) {
        call(inventory, OPEN);
    }

    public static void onClose(Inventory inventory) {
        call(inventory, CLOSE);
    }

    /**
     * 1.2.5's {@code IInventory.getStackInSlotOnClosing(slot)}: a mod inventory's own, else the slot's
     * stack, taken out of the slot, as 1.2.5's inventories answer.
     */
    public static ItemStack takeQuietly(Inventory inventory, int slot) {
        Method own;
        try {
            own = inventory.getClass().getMethod(TAKE_QUIETLY, int.class);
            own.setAccessible(true); // an inventory of a class that is not public answers too
        } catch (NoSuchMethodException none) {
            ItemStack stack = inventory.getItem(slot);
            inventory.setItem(slot, null);
            return stack;
        }
        return (ItemStack) Overrides.call(own, inventory, slot);
    }

    private static void call(Inventory inventory, String name) {
        Method method;
        try {
            method = inventory.getClass().getMethod(name);
            method.setAccessible(true);
        } catch (NoSuchMethodException none) {
            return;
        }
        try {
            method.invoke(inventory);
        } catch (IllegalAccessException | InvocationTargetException error) {
            throw new IllegalStateException("1.2.5 bridge: " + name + " of " + inventory, error);
        }
    }
}
