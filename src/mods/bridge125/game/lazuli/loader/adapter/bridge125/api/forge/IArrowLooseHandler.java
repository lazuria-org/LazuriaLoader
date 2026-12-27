package lazuli.loader.adapter.bridge125.api.forge;

import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

/** Forge 1.2.5's handler asked when a player lets go of a drawn bow ({@link ForgeHooks#onArrowLoose}). */
public interface IArrowLooseHandler {
    /** True when the handler took the shot, so the bow shoots nothing. */
    boolean onArrowLoose(ItemStack stack, World world, PlayerEntity player, int heldTime);
}
