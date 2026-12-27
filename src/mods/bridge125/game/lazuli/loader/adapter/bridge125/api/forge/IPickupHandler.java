package lazuli.loader.adapter.bridge125.api.forge;

import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.mob.player.PlayerEntity;

/**
 * Forge 1.2.5's pickup handler: asked when a player touches an item it may pick up, before Beta's
 * pickup ({@code api/era/ForgeEvents.pickup}); false keeps the item on the ground this time.
 */
public interface IPickupHandler {
    boolean onItemPickup(PlayerEntity player, ItemEntity item);
}
