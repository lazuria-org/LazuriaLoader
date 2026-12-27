package lazuli.loader.adapter.bridge125.api.forge;

import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.item.ItemStack;

/**
 * Forge 1.2.5's destroy tool handler: told when a used up tool has left the player's hand
 * ({@code api/era/ForgeEvents.toolDestroyed}).
 */
public interface IDestroyToolHandler {
    void onDestroyCurrentItem(PlayerEntity player, ItemStack stack);
}
