package lazuli.loader.adapter.bridge125.api.forge;

import net.minecraft.world.World;

/**
 * Forge 1.2.5's bonemeal handler: asked, in registration order, when bonemeal is used on a block, before
 * Beta's own use; the first that answers true has used the bonemeal, and one is taken from the stack.
 */
public interface IBonemealHandler {
    boolean onUseBonemeal(World world, int blockID, int x, int y, int z);
}
