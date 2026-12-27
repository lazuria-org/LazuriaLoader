package lazuli.loader.adapter.bridge125.api.forge;

import net.minecraft.client.render.world.WorldRenderer;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.world.HitResult;

/**
 * Forge 1.2.5's highlight handler: asked before Beta draws the mining progress and outline of the
 * block the player looks at; true draws neither ({@code api/era/ForgeEvents.miningProgress}).
 */
public interface IHighlightHandler {
    boolean onBlockHighlight(WorldRenderer renderer, PlayerEntity player, HitResult hit, int mode,
            ItemStack held, float partial);
}
