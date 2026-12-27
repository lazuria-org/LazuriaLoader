package lazuria.mods.bridge125.api.era;

import java.lang.reflect.Method;
import net.minecraft.block.Block;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.item.FoodItem;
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

    private static final java.util.Set<Item> NO_REPAIR = java.util.Collections.newSetFromMap(
            new java.util.WeakHashMap<Item, Boolean>());

    /**
     * Forge's {@code Item.setNoRepair()}: kept for {@link #isRepairable}. It stops 1.2.5's crafting grid
     * from repairing the item (two damaged ones into one), and Beta's grid repairs no item at all.
     */
    public static synchronized Item setNoRepair(Item item) {
        NO_REPAIR.add(item);
        return item;
    }

    public static Item setNoRepairSuper(Item item) {
        return setNoRepair(item);
    }

    /** Forge's {@code Item.canRepair} field: true until {@link #setNoRepair}, kept in the same set. */
    public static synchronized boolean canRepair(Item item) {
        return !NO_REPAIR.contains(item);
    }

    public static synchronized void canRepair(Item item, boolean repair) {
        if (repair) {
            NO_REPAIR.remove(item);
        } else {
            NO_REPAIR.add(item);
        }
    }

    private static final Overrides REPAIRABLE = new Overrides("isRepairable");

    /** Forge's {@code isRepairable()}, which a mod asks: the item's override, else damageable and not set to no repair. */
    public static boolean isRepairable(Item item) {
        java.lang.reflect.Method own = REPAIRABLE.of(item);
        return own != null ? (Boolean) Overrides.call(own, item) : isRepairableSuper(item);
    }

    public static synchronized boolean isRepairableSuper(Item item) {
        return item.isDamageable() && !NO_REPAIR.contains(item);
    }

    private static final Overrides RARITY = new Overrides("m_31887208", ItemStack.class);
    private static final Overrides SHARE_TAG = new Overrides("m_72719397");

    /** 1.2.5's {@code Item.getRarity(stack)}: the item's override, else 1.2.5's default, common (Beta has no enchanting). */
    public static Enum<?> rarity(Item item, ItemStack stack) {
        Method own = RARITY.of(item);
        return own != null ? (Enum<?>) Overrides.call(own, item, stack) : raritySuper(item, stack);
    }

    public static Enum<?> raritySuper(Item item, ItemStack stack) {
        try {
            return (Enum<?>) Vanilla.type("C_63730827").getField("f_29554159").get(null);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("1.2.5 bridge: the common rarity", error);
        }
    }

    /** 1.2.5's {@code Item.getShareTag()}: the item's override, else 1.2.5's default, false. */
    public static boolean shareTag(Item item) {
        Method own = SHARE_TAG.of(item);
        return own != null && (Boolean) Overrides.call(own, item);
    }

    public static boolean shareTagSuper(Item item) {
        return false;
    }

    /** 1.2.5's {@code ItemFood.setAlwaysEdible()}: Beta has no hunger, so any food is eaten at any time already. */
    public static FoodItem alwaysEdible(FoodItem food) {
        return food;
    }

    public static FoodItem alwaysEdibleSuper(FoodItem food) {
        return food;
    }

    /**
     * 1.2.5's {@code ItemFood.setPotionEffect(id, seconds, amplifier, chance)}, a food's status effect (rotten
     * flesh's hunger): Beta has no status effects, so the food gives none, as it gives no saturation.
     */
    public static FoodItem foodEffect(FoodItem food, int effect, int seconds, int amplifier, float chance) {
        return food;
    }

    public static FoodItem foodEffectSuper(FoodItem food, int effect, int seconds, int amplifier, float chance) {
        return food;
    }

    /**
     * 1.2.5's armor material, which a 1.2.5 armor item is built with: Beta's armor item takes the number of
     * the material it draws and wears as (cloth 0, chain 1, iron 2, diamond 3, gold 4) and has Beta's
     * protection and durability for it. A mod material (Forge's {@code EnumHelper}) is built as cloth and then
     * takes its own ({@link ArmorTiers}).
     */
    public static int armorMaterial(Object material) {
        // 1.2.5's CLOTH, CHAIN, IRON, DIAMOND and GOLD, in Beta's order
        String[] tiers = {"f_06228876", "f_53761550", "f_82512133", "f_07920347", "f_55142482"};
        for (int i = 0; i < tiers.length; i++) {
            try {
                if (material.getClass().getField(tiers[i]).get(null) == material) {
                    return i;
                }
            } catch (ReflectiveOperationException error) {
                throw new IllegalStateException("1.2.5 bridge: the armor materials", error);
            }
        }
        return ArmorTiers.building(material); // a mod's, which the armor takes after it is built
    }

    /**
     * Forge's {@code EntityMinecart.getItemsDropped()}: what a broken cart drops, as Beta drops it: the minecart,
     * and a chest or furnace for a chest or furnace cart (a chest cart's contents spill on their own).
     */
    public static java.util.List<ItemStack> cartDrops(net.minecraft.entity.vehicle.MinecartEntity cart) {
        java.util.List<ItemStack> drops = new java.util.ArrayList<>();
        drops.add(new ItemStack(Item.MINECART));
        if (cart.type == 1) {
            drops.add(new ItemStack(Block.CHEST));
        } else if (cart.type == 2) {
            drops.add(new ItemStack(Block.FURNACE));
        }
        return drops;
    }

    public static java.util.List<ItemStack> cartDropsSuper(net.minecraft.entity.vehicle.MinecartEntity cart) {
        return cartDrops(cart);
    }

    /**
     * 1.2.5's {@code ItemDoor.placeDoorBlock(world, x, y, z, facing, door)}: the door's two halves as Beta's
     * door item places them. A door with a door of its kind or more solid blocks on its right opens the
     * other way; Beta keeps that as a turned facing with the open bit, where 1.2.5 keeps a hinge bit.
     */
    public static void placeDoor(World world, int x, int y, int z, int facing, Block door) {
        int dx = facing == 1 ? -1 : facing == 3 ? 1 : 0;
        int dz = facing == 0 ? 1 : facing == 2 ? -1 : 0;
        int left = solid(world, x - dx, y, z - dz) + solid(world, x - dx, y + 1, z - dz);
        int right = solid(world, x + dx, y, z + dz) + solid(world, x + dx, y + 1, z + dz);
        boolean doorLeft = world.getBlock(x - dx, y, z - dz) == door.id || world.getBlock(x - dx, y + 1, z - dz) == door.id;
        boolean doorRight = world.getBlock(x + dx, y, z + dz) == door.id
                || world.getBlock(x + dx, y + 1, z + dz) == door.id;
        int metadata = doorLeft && !doorRight || right > left ? (facing - 1 & 3) + 4 : facing;
        world.suppressNeighborChangedUpdates = true;
        world.setBlockWithMetadata(x, y, z, door.id, metadata);
        world.setBlockWithMetadata(x, y + 1, z, door.id, metadata + 8);
        world.suppressNeighborChangedUpdates = false;
        world.updateNeighbors(x, y, z, door.id);
        world.updateNeighbors(x, y + 1, z, door.id);
    }

    private static int solid(World world, int x, int y, int z) {
        return world.isSolidBlock(x, y, z) ? 1 : 0;
    }

    /** 1.2.5's {@code BlockMushroom.fertilizeMushroom}: Beta has no huge mushrooms, so the game stops, naming it. */
    public static boolean growMushroom(net.minecraft.block.MushroomPlantBlock mushroom, World world, int x, int y, int z, java.util.Random random) {
        throw new IllegalStateException("1.2.5 bridge: Beta 1.7.3 has no huge mushrooms, so the mushroom at " + x
                + " " + y + " " + z + " cannot grow into one");
    }

    public static boolean growMushroomSuper(net.minecraft.block.MushroomPlantBlock mushroom, World world, int x, int y,
            int z, java.util.Random random) {
        return growMushroom(mushroom, world, x, y, z, random);
    }

    /** 1.2.5's {@code ItemTool.efficiencyOnProperMaterial}, which a mod's tool sets; private on Beta. */
    public static float miningSpeed(net.minecraft.item.ToolItem tool) {
        return (Float) lazuria.hooks.b173.Access.tool_mining_speed(tool);
    }

    public static void miningSpeed(net.minecraft.item.ToolItem tool, float speed) {
        lazuria.hooks.b173.Access.tool_mining_speed_set(tool, speed);
    }

    public static int attackDamage(net.minecraft.item.ToolItem tool) {
        return (Integer) lazuria.hooks.b173.Access.tool_attack_damage(tool);
    }

    public static void attackDamage(net.minecraft.item.ToolItem tool, int damage) {
        lazuria.hooks.b173.Access.tool_attack_damage_set(tool, damage);
    }

    /** 1.2.5's food saturation, which a 1.2.5 food item is built with: Beta has no hunger, so none is kept. */
    public static void saturation(float saturation) {
    }

    /** Whether wolves eat a 1.2.5 food item: as Beta's. */
    public static boolean wolfFood(boolean wolves) {
        return wolves;
    }

    /** A 1.2.5 food item just built: 64 stack, as 1.2.5's food, where Beta's constructor lets one. */
    public static void stacked(Object food) {
        ((Item) food).maxStackSize = 64;
    }

    /** Seeds for a soil other than farmland, with their crop and soil, which Beta's seeds plant on. */
    private static final java.util.Map<Item, int[]> SOILS = new java.util.IdentityHashMap<>();
    private static int[] pending;

    /** 1.2.5's seeds' crop and soil, taken before Beta builds the seeds with the crop alone. */
    /**
     * 1.2.5's {@code ItemTree(id, block)}: Beta's {@code LogItem(id)} places the block of its id with the stack's
     * metadata, as 1.2.5's does; the block only gave 1.2.5's item its sprite, and Beta's draws the log's.
     */
    public static void treeBlock(Block block) {
    }

    public static void seedSoil(int crop, int soil) {
        pending = soil == Block.FARMLAND.id ? null : new int[] {crop, soil};
    }

    public static void seeded(Object seeds) {
        if (pending != null) {
            SOILS.put((Item) seeds, pending);
            pending = null;
        }
    }

    /**
     * 1.2.5's {@code ItemSeeds.onItemUse} for seeds of another soil, which Beta's {@code useOn} asks first:
     * on the soil's top face with air above, the crop is planted and one seed used. -1 for Beta's seeds.
     */
    public static int plant(Object seeds, ItemStack stack, PlayerEntity player, World world, int x, int y, int z,
            int face) {
        int[] soil = SOILS.get(seeds);
        if (soil == null) {
            return -1;
        }
        if (face != 1 || world.getBlock(x, y, z) != soil[1] || !world.isAir(x, y + 1, z)) {
            return 0;
        }
        world.setBlock(x, y + 1, z, soil[0]);
        stack.size--;
        return 1;
    }
}
