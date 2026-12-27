package lazuli.loader.adapter.bridge125.api.forge;

import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

/**
 * Forge 1.2.5's hoe handler: asked, in registration order, when a mod's hoe calls
 * {@link ForgeHooks#onUseHoe}; true means the handler used the hoe there. Beta's own hoe asks none.
 */
public interface IHoeHandler {
    boolean onUseHoe(ItemStack hoe, PlayerEntity player, World world, int x, int y, int z);
}
