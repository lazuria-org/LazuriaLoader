package lazuli.loader.adapter.modloader.server;

import java.util.HashSet;
import java.util.Set;
import net.minecraft.block.Block;
import net.minecraft.crafting.CraftingManager;
import net.minecraft.crafting.SmeltingManager;
import net.minecraft.crafting.recipe.Recipe;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.locale.I18n;
import net.minecraft.stat.ItemStat;

/**
 * ModLoader's statistics for mod content, registered after ModsLoaded: blocks mined, items used and
 * broken, and items crafted (every crafting and smelting result), each only when the game has none.
 */
public final class Stats {
    private static final int MINED = 16777216;
    private static final int CRAFTED = 16842752;
    private static final int USED = 16908288;
    private static final int BROKEN = 16973824;

    private Stats() {
    }

    @SuppressWarnings("unchecked")
    public static void register() {
        for (int i = 0; i < Block.BY_ID.length; i++) {
            Block block = Block.BY_ID[i];
            if (!known(MINED + i) && block != null && block.hasStats()) {
                String key = I18n.translate("stat.mineBlock", block.getName());
                net.minecraft.stat.Stats.BLOCKS_MINED[i] = new ItemStat(MINED + i, key, i).register();
                net.minecraft.stat.Stats.MINED.add(net.minecraft.stat.Stats.BLOCKS_MINED[i]);
            }
        }
        for (int j = 0; j < Item.BY_ID.length; j++) {
            Item item = Item.BY_ID[j];
            if (!known(USED + j) && item != null) {
                String key = I18n.translate("stat.useItem", item.getDisplayName());
                net.minecraft.stat.Stats.ITEMS_USED[j] = new ItemStat(USED + j, key, j).register();
                if (j >= Block.BY_ID.length) {
                    net.minecraft.stat.Stats.USED.add(net.minecraft.stat.Stats.ITEMS_USED[j]);
                }
            }
            if (!known(BROKEN + j) && item != null && item.isDamageable()) {
                String key = I18n.translate("stat.breakItem", item.getDisplayName());
                net.minecraft.stat.Stats.ITEMS_BROKEN[j] = new ItemStat(BROKEN + j, key, j).register();
            }
        }
        Set<Integer> results = new HashSet<>();
        for (Object recipe : CraftingManager.getInstance().getRecipes()) {
            results.add(((Recipe) recipe).getResult().id);
        }
        for (Object result : SmeltingManager.getInstance().getRecipes().values()) {
            results.add(((ItemStack) result).id);
        }
        for (int k : results) {
            if (!known(CRAFTED + k) && Item.BY_ID[k] != null) {
                String key = I18n.translate("stat.craftItem", Item.BY_ID[k].getDisplayName());
                net.minecraft.stat.Stats.ITEMS_CRAFTED[k] = new ItemStat(CRAFTED + k, key, k).register();
            }
        }
    }

    private static boolean known(int id) {
        return net.minecraft.stat.Stats.BY_ID.containsKey(id);
    }
}
