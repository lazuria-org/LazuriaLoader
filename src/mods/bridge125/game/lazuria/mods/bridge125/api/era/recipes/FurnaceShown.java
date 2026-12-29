package lazuria.mods.bridge125.api.era.recipes;

import java.util.List;
import lazuria.mods.bridge125.api.era.BlockEntities;
import lazuria.mods.bridge125.api.era.ItemProbes;
import lazuria.mods.bridge125.api.era.Smelting;
import net.minecraft.crafting.SmeltingManager;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/**
 * What a furnace does with 1.2.5's things, for How Many Items' furnace tab: Forge's recipes by metadata, which Beta's table by
 * item knows nothing of, and the fuels 1.2.5's mods tell, for which the tab asks Beta's mods alone.
 */
public final class FurnaceShown {
    private static final int KINDS = 16;

    private FurnaceShown() {
    }

    /**
     * Adds to a page's recipes ({result, input} each) those by metadata that make {@code stack}, or with {@code uses} take
     * it, or all when it is null: for the tab whose own are the game's.
     */
    public static void smelted(Object own, List<Object> shown, Object stack, boolean uses) {
        if (own != SmeltingManager.getInstance().getRecipes()) {
            return;
        }
        ItemStack asked = (ItemStack) stack;
        for (ItemStack[] each : Smelting.byMetadata()) {
            if (asked == null || same(uses ? each[0] : each[1], asked)) {
                shown.add(new ItemStack[] {each[1], each[0]});
            }
        }
    }

    private static boolean same(ItemStack one, ItemStack asked) {
        return one.id == asked.id && (one.getMetadata() == asked.getMetadata() || !asked.getItem().hasCustomData());
    }

    /** Adds each kind of a 1.2.5 mod's items that burns. */
    public static void fuels(Object own, List<Object> fuels) {
        if (own != SmeltingManager.getInstance().getRecipes()) {
            return;
        }
        for (Item item : ItemProbes.era125()) {
            for (int damage = 0; damage < (item.hasCustomData() ? KINDS : 1); damage++) {
                ItemStack stack = new ItemStack(item, 1, damage);
                try {
                    if (BlockEntities.fuelTime(stack) > 0 && item.getTranslationKey(stack) != null) {
                        fuels.add(stack);
                    }
                } catch (RuntimeException unknown) {
                    // a damage the item does not know
                }
            }
        }
    }
}
