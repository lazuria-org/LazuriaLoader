package lazuli.loader.adapter.bridge125.api.era;

import java.lang.reflect.Method;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

/** Forge 1.2.5's item hooks that Beta's code calls through the bridge's game patches. */
public final class Items {
    private static final Overrides USE_FIRST = new Overrides("onItemUseFirst", ItemStack.class, PlayerEntity.class,
            World.class, int.class, int.class, int.class, int.class);

    private Items() {
    }

    /**
     * Forge's first question on a right click on a block, before the block is used: the held item's
     * {@code onItemUseFirst}, when its class overrides it. True ends the click there.
     */
    public static boolean useFirst(ItemStack stack, PlayerEntity player, World world, int x, int y, int z, int side) {
        Item item = stack == null ? null : stack.getItem();
        Method own = item == null ? null : USE_FIRST.of(item);
        return own != null && (Boolean) Overrides.call(own, item, stack, player, world, x, y, z, side);
    }

    /** A mod's own call of {@code onItemUseFirst}: the item's override, else Forge's default, false. */
    public static boolean useFirst(Item item, ItemStack stack, PlayerEntity player, World world, int x, int y, int z,
            int side) {
        Method own = USE_FIRST.of(item);
        return own != null && (Boolean) Overrides.call(own, item, stack, player, world, x, y, z, side);
    }

    public static boolean useFirstSuper(Item item, ItemStack stack, PlayerEntity player, World world, int x, int y,
            int z, int side) {
        return false;
    }
}
