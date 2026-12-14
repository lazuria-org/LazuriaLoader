package lazuli.loader.adapter.bridge125.api.era;

import lazuli.loader.adapter.bridge125.api.forge.MinecraftForge;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.HitResult;
import net.minecraft.world.World;

/**
 * Where Forge 1.2.5's patched game code tells the handlers mods register with {@code MinecraftForge},
 * Beta's code calls here while 1.2.5 mods are installed (the loader's {@code HandlerSites}).
 */
public final class ForgeEvents {
    private ForgeEvents() {
    }

    /**
     * An empty bucket's use, before Beta's own: the block the player looks at (liquids too, as the
     * bucket looks) goes to the bucket handlers, and a full bucket one answers ends the use.
     */
    public static ItemStack bucket(Item bucket, ItemStack stack, World world, PlayerEntity player) {
        if (bucket != Item.BUCKET) {
            return null;
        }
        HitResult hit = Items.useTarget(bucket, world, player, true);
        if (hit == null || hit.type != net.minecraft.world.HitResult__Type.BLOCK) {
            return null;
        }
        return MinecraftForge.fillCustomBucket(world, hit.x, hit.y, hit.z);
    }
}
