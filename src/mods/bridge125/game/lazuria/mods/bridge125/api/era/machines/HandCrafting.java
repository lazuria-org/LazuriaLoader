package lazuria.mods.bridge125.api.era.machines;

import java.util.HashSet;
import java.util.Set;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/** A table has no player to receive a second output or to run a crafting slot's callbacks. */
public final class HandCrafting {
    private static final Set<Item> TOOLS = new HashSet<>();
    private static final Set<Item> CHARGED = new HashSet<>();
    private static final Set<Item> FITTED = new HashSet<>();
    private static Item basic;
    private static Item tank;

    private HandCrafting() {
    }

    public static void tool(Item item) {
        TOOLS.add(item);
    }

    public static void charged(Item item) {
        CHARGED.add(item);
    }

    public static void cart(Item item, Enum<?> type) {
        if ("BASIC".equals(type.name())) {
            basic = item;
        } else {
            FITTED.add(item);
            if ("TANK".equals(type.name())) {
                tank = item;
            }
        }
    }

    /** Reject both the preview and the purchase so the table refunds its sources as for a missing recipe. */
    public static ItemStack automatic(Inventory grid, ItemStack result) {
        if (result == null) {
            return null;
        }
        Item output = result.getItem();
        for (int i = 0; i < grid.getSize(); i++) {
            ItemStack ingredient = grid.getItem(i);
            if (ingredient == null) {
                continue;
            }
            Item input = ingredient.getItem();
            if (TOOLS.contains(input) || (CHARGED.contains(input) && CHARGED.contains(output))
                    || (FITTED.contains(input) && output == basic) || (tank != null && input == tank && output == tank)) {
                return null;
            }
        }
        return result;
    }
}
