package lazuli.loader.adapter.bridge125.api.forge;

import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

/**
 * Forge 1.2.5's bucket handler: asked, when an empty bucket is used on a block, for the full bucket
 * it becomes (taking the liquid itself), or {@code null} when the block is not its liquid.
 */
public interface IBucketHandler {
    ItemStack fillCustomBucket(World world, int x, int y, int z);
}
