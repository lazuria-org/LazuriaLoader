package lazuria.mods.bridge125.api.era.machines;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import lazuria.mods.bridge125.api.ModLoader;
import lazuria.mods.bridge125.api.era.ItemStacks;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;

/** A table has no player to receive a second output or to run a crafting slot's callbacks. */
public final class HandCrafting {
    private static final Set<Item> TOOLS = new HashSet<>();
    private static final Map<Item, String> CHARGED = new HashMap<>();
    private static final Set<Item> WARNED = new HashSet<>();
    private static final Set<Item> FITTED = new HashSet<>();
    private static Item basic;
    private static Item tank;

    private HandCrafting() {
    }

    public static void tool(Item item) {
        TOOLS.add(item);
    }

    public static void charged(Item item) {
        charged(item, null);
    }

    public static void charged(Item item, String key) {
        CHARGED.put(item, key);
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
            if (TOOLS.contains(input)) {
                return byHand(output, "wear the tool");
            }
            if (CHARGED.containsKey(input) && CHARGED.containsKey(output)) {
                String key = CHARGED.get(input);
                NbtCompound tag = ItemStacks.nbt(ingredient);
                if (key == null || tag != null && tag.getInt(key) > 0) {
                    return byHand(output, "transfer charge");
                }
            }
            if ((FITTED.contains(input) && output == basic) || (tank != null && input == tank && output == tank)) {
                return byHand(output, "return cart parts");
            }
        }
        return result;
    }

    private static ItemStack byHand(Item output, String reason) {
        if (WARNED.add(output)) {
            ModLoader.getLogger().warning("Automatic table cannot " + reason + ". Use a crafting bench for item " + output.id);
        }
        return null;
    }
}
