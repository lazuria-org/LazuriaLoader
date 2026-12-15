package lazuli.loader.adapter.bridge125.api.era;

import java.lang.reflect.Method;
import java.util.List;
import net.minecraft.block.Block;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

/**
 * Forge 1.2.5's shears on a mod block that is shearable ({@code IShearable}): as the player starts breaking it, the
 * block answers whether it may be sheared and what it drops for it, those stacks drop where it stands and the shears
 * take one use; then the block breaks as any other. Beta's own leaves keep Beta's shearing.
 */
public final class Shears {
    private static final Overrides SHEARABLE = new Overrides("isShearable", ItemStack.class, World.class, int.class,
            int.class, int.class);
    private static final Overrides SHEARED = new Overrides("onSheared", ItemStack.class, World.class, int.class,
            int.class, int.class, int.class);

    private Shears() {
    }

    /** Beta's shears in the player's hand starting to break the block. */
    static void started(ItemStack held, Block block, World world, PlayerEntity player, int x, int y, int z) {
        if (held == null || held.getItem() != Item.SHEARS) {
            return;
        }
        Method shearable = SHEARABLE.of(block);
        Method sheared = SHEARED.of(block);
        if (shearable == null || sheared == null || !(Boolean) Overrides.call(shearable, block, held, world, x, y, z)) {
            return;
        }
        List<?> drops = (List<?>) Overrides.call(sheared, block, held, world, x, y, z, 0);
        for (Object stack : drops == null ? java.util.Collections.emptyList() : drops) {
            block.dropItem(world, x, y, z, (ItemStack) stack);
        }
        held.takeDamageAndBreak(1, player);
    }
}
