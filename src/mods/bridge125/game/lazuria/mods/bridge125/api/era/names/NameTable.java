package lazuria.mods.bridge125.api.era.names;

import java.util.HashMap;
import java.util.Map;
import lazuria.mods.bridge125.api.era.Tooltips;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/**
 * The names of 1.2.5 items in the game's language table (rule {@code bridge125.name-table}). Beta has no {@code
 * Item.getItemDisplayName}: its code and its mods look a name up as {@code <key>.name}, and a 1.2.5 mod that names its items
 * in that method alone leaves no such line, so a Beta mod showed "tile.harvester.0.name" over a machine. Once the 1.2.5 mods
 * have loaded, each item's own name fills the line the table lacks; no line is replaced, and one that several kinds share
 * under different names (Thaumcraft's artifacts) stays out, as it would name all but one of them wrong.
 */
public final class NameTable {
    /** The damages an item of several kinds is asked for, as a block's metadata has them. */
    private static final int KINDS = 16;

    private NameTable() {
    }

    /** Adds the lines {@code items} lack to {@code table}. */
    public static void fill(Iterable<Item> items, Map<Object, Object> table) {
        Map<String, String> names = new HashMap<>();
        for (Item item : items) {
            for (int damage = 0; damage < (item.hasCustomData() ? KINDS : 1); damage++) {
                try {
                    ItemStack stack = new ItemStack(item, 1, damage);
                    String key = item.getTranslationKey(stack);
                    String line = key + ".name";
                    String name = table.containsKey(line) ? "" : Tooltips.displayName(item, stack);
                    if (name != null && !name.trim().isEmpty() && !name.equals(line) && !name.equals(key)) {
                        names.merge(line, name.trim(), (one, other) -> one.equals(other) ? one : "");
                    }
                } catch (RuntimeException unknown) {
                    // a damage the item does not know has no name (ItemProbes)
                }
            }
        }
        names.values().removeIf(String::isEmpty);
        table.putAll(names);
    }
}
