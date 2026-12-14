package lazuli.loader.adapter.bridge125.api.forge;

import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;

/** Forge 1.2.5's crafting handler: told of each stack a player takes from a crafting grid. */
public interface ICraftingHandler {
    void onTakenFromCrafting(PlayerEntity player, ItemStack stack, Inventory grid);
}
