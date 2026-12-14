package lazuli.loader.adapter.bridge125.api.era;

import java.lang.reflect.Method;
import net.minecraft.block.Block;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.HitResult;
import net.minecraft.world.World;

/**
 * Forge 1.2.5's item hooks that Beta's code calls through the bridge's game patches, and 1.2.5's item
 * members Beta lacks: the ray from the player's eyes, potion ingredients, and the arguments of a
 * 1.2.5 food's or seeds' constructor Beta has no place for (the loader's {@code Ctors}).
 */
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

    /**
     * 1.2.5's {@code getMovingObjectPositionFromPlayer(world, player, liquids)}: the block a ray from
     * the player's eyes meets within 5 blocks along where the player looks, liquids too if asked.
     */
    public static HitResult useTarget(Item item, World world, PlayerEntity player, boolean liquids) {
        double eyeY = player.y + 1.62 - player.eyeHeight;
        float yaw = -player.yaw * RADIANS - (float) Math.PI;
        float pitch = -player.pitch * RADIANS;
        float across = MathHelper.cos(pitch);
        double reach = 5.0;
        double dx = MathHelper.sin(yaw) * across * reach;
        double dy = MathHelper.sin(pitch) * reach;
        double dz = MathHelper.cos(yaw) * across * reach;
        Vec3d from = Vec3d.fromPool(player.x, eyeY, player.z);
        Vec3d to = Vec3d.fromPool(player.x + dx, eyeY + dy, player.z + dz);
        return world.rayTrace(from, to, liquids);
    }

    public static HitResult useTargetSuper(Item item, World world, PlayerEntity player, boolean liquids) {
        return useTarget(item, world, player, liquids);
    }

    private static final float RADIANS = (float) (Math.PI / 180.0);

    /** 1.2.5's potion ingredient of each item that has one ({@code setPotionEffect}): Beta's items have none. */
    private static final java.util.Map<Item, String> INGREDIENTS = new java.util.HashMap<>();

    public static synchronized Item setPotionIngredient(Item item, String ingredient) {
        INGREDIENTS.put(item, ingredient);
        return item;
    }

    public static synchronized String potionIngredient(Item item) {
        return INGREDIENTS.get(item);
    }

    public static synchronized boolean isPotionIngredient(Item item) {
        return INGREDIENTS.get(item) != null;
    }

    /**
     * Forge's {@code Item.setNoRepair()}: nothing to keep. It stops 1.2.5's crafting grid from
     * repairing the item (two damaged ones into one), and Beta's grid repairs no item at all.
     */
    public static Item setNoRepair(Item item) {
        return item;
    }

    public static Item setNoRepairSuper(Item item) {
        return item;
    }

    /** 1.2.5's food saturation, which a 1.2.5 food item is built with: Beta has no hunger, so none is kept. */
    public static void saturation(float saturation) {
    }

    /**
     * 1.2.5's seeds' soil: Beta's seeds go on farmland only, so seeds for another soil stop the game,
     * naming it, rather than plant on farmland.
     */
    public static void seedSoil(int soil) {
        if (soil != Block.FARMLAND.id) {
            throw new IllegalStateException("1.2.5 bridge: seeds for the soil " + soil
                    + ", which Beta 1.7.3 seeds do not plant on (farmland only)");
        }
    }
}
