package lazuli.loader.adapter.bridge125.api.era;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import net.minecraft.inventory.Inventory;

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

    private Inventories() {
    }

    public static void onOpen(Inventory inventory) {
        call(inventory, OPEN);
    }

    public static void onClose(Inventory inventory) {
        call(inventory, CLOSE);
    }

    private static void call(Inventory inventory, String name) {
        Method method;
        try {
            method = inventory.getClass().getMethod(name);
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
