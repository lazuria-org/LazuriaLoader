package lazuli.loader.adapter.bridge125.api.fml.client;

import lazuli.loader.adapter.bridge125.api.ModLoader;
import lazuli.loader.adapter.bridge125.api.forge.ForgeHooks;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;

/**
 * The part of Forge ModLoader's client handler a 1.2.5 mod calls: telling the mods a stack was crafted, as a
 * machine crafting for a player does (Tube Stuff's auto crafting table).
 */
public final class FMLClientHandler {
    private static final FMLClientHandler INSTANCE = new FMLClientHandler();

    private FMLClientHandler() {
    }

    public static FMLClientHandler instance() {
        return INSTANCE;
    }

    /** Each mod's {@code takenFromCrafting}, then Forge's crafting handlers, as a crafted stack is. */
    public void onItemCrafted(PlayerEntity player, ItemStack stack, Inventory grid) {
        ModLoader.takenFromCrafting(player, stack, grid);
        ForgeHooks.onTakenFromCrafting(player, stack, grid);
    }
}
