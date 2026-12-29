package lazuria.mods.bridge125.api.era;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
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

    /** An inventory can trim even a legal stack when the receiving slot holds less. */
    public static int limit(ItemStack stack, Inventory inventory) {
        return Math.min(stack.getMaxSize(), inventory.getMaxStackSize());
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
