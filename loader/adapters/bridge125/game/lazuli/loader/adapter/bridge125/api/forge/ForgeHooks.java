package lazuli.loader.adapter.bridge125.api.forge;

import java.util.ArrayList;
import java.util.List;
import lazuli.loader.adapter.bridge125.api.era.Harvest;
import lazuli.loader.hooks.b173.Access;
import net.minecraft.block.Block;
import net.minecraft.block.entity.FurnaceBlockEntity;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;

/**
 * The part of Forge 1.2.5's {@code ForgeHooks} the bridge carries out: harvest levels and tool
 * classes ({@link Harvest}), a stack's furnace burn time and the fuel handlers, the crafting handlers
 * told of a crafted stack, the pickup handlers asked before a pickup, the hoe handlers and the entity
 * interaction handlers, the bonemeal handlers and grass plants ({@code api/era/Grass}) and the arrow loose
 * handlers. A member missing here refuses the mod that calls it.
 */
public class ForgeHooks {
    static final List<ICraftingHandler> CRAFTING_HANDLERS = new ArrayList<>();
    static final List<IPickupHandler> PICKUP_HANDLERS = new java.util.concurrent.CopyOnWriteArrayList<>();
    /** Forge's tables of tool classes and harvest levels, which mods read by reflection ({@link Harvest#forgeView}). */
    static final java.util.Map<Object, Object> toolClasses = Harvest.forgeView(true);
    static final java.util.Map<Object, Object> toolHarvestLevels = Harvest.forgeView(false);
    static final List<IFuelHandler> FUEL_HANDLERS = new java.util.concurrent.CopyOnWriteArrayList<>();
    static final List<IHoeHandler> HOE_HANDLERS = new java.util.concurrent.CopyOnWriteArrayList<>();
    static final List<IEntityInteractHandler> INTERACT_HANDLERS = new java.util.concurrent.CopyOnWriteArrayList<>();
    static final List<IArrowLooseHandler> ARROW_LOOSE_HANDLERS = new java.util.concurrent.CopyOnWriteArrayList<>();

    public static boolean canHarvestBlock(Block block, PlayerEntity player, int metadata) {
        return Harvest.toolHarvests(block, player, metadata);
    }

    public static float blockStrength(Block block, PlayerEntity player, int metadata) {
        return Harvest.strength(block, player, metadata);
    }

    public static boolean isToolEffective(ItemStack stack, Block block, int metadata) {
        return Harvest.effective(stack, block, metadata);
    }

    /** The furnace's burn time of the stack: Beta's own, else the mods' fuel (the {@code item.fuel} site). */
    public static int getItemBurnTime(ItemStack stack) {
        return stack == null ? 0 : (Integer) Access.furnace_fuel_time(new FurnaceBlockEntity(), stack);
    }

    /** The fuel handlers' burn time of the stack: the first above 0 in registration order, else 0. */
    public static int fuelHandlersBurnTime(ItemStack stack) {
        for (IFuelHandler handler : FUEL_HANDLERS) {
            int time = handler.getItemBurnTime(stack);
            if (time > 0) {
                return time;
            }
        }
        return 0;
    }

    /** Whether a hoe handler used the hoe on the block: the first that answers true, in registration order. */
    public static boolean onUseHoe(ItemStack hoe, PlayerEntity player, net.minecraft.world.World world, int x, int y,
            int z) {
        for (IHoeHandler handler : HOE_HANDLERS) {
            if (handler.onUseHoe(hoe, player, world, x, y, z)) {
                return true;
            }
        }
        return false;
    }

    /** Whether the player may attack or use the entity: each handler in registration order, until one says no. */
    public static boolean onEntityInteract(PlayerEntity player, net.minecraft.entity.Entity entity, boolean attack) {
        for (IEntityInteractHandler handler : INTERACT_HANDLERS) {
            if (!handler.onEntityInteract(player, entity, attack)) {
                return false;
            }
        }
        return true;
    }

    /** Whether the player picks the item up: each pickup handler in registration order, until one says no. */
    public static boolean onItemPickup(PlayerEntity player, net.minecraft.entity.ItemEntity item) {
        for (IPickupHandler handler : PICKUP_HANDLERS) {
            if (!handler.onItemPickup(player, item)) {
                return false;
            }
        }
        return true;
    }

    /** Each crafting handler, in registration order, as Forge tells them of a stack taken from a grid. */
    public static void onTakenFromCrafting(PlayerEntity player, ItemStack stack, Inventory grid) {
        for (ICraftingHandler handler : CRAFTING_HANDLERS) {
            handler.onTakenFromCrafting(player, stack, grid);
        }
    }

    /** Forge's minecart handler calls, as Beta's patched minecart makes them ({@code api/era/CartEvents}). */
    public static boolean onMinecartInteract(net.minecraft.entity.vehicle.MinecartEntity cart, PlayerEntity player) {
        return lazuli.loader.adapter.bridge125.api.era.CartEvents.interact(cart, player);
    }

    public static void onMinecartUpdate(net.minecraft.entity.vehicle.MinecartEntity cart, int x, int y, int z) {
        lazuli.loader.adapter.bridge125.api.era.CartEvents.told(cart, x, y, z);
    }

    public static void onMinecartEntityCollision(net.minecraft.entity.vehicle.MinecartEntity cart,
            net.minecraft.entity.Entity other) {
        lazuli.loader.adapter.bridge125.api.era.CartEvents.touched(cart, other);
    }

    /** Asked by a mod's bonemeal: whether a bonemeal handler used it on the block ({@code api/era/Grass}). */
    public static boolean onUseBonemeal(net.minecraft.world.World world, int block, int x, int y, int z) {
        return lazuli.loader.adapter.bridge125.api.era.Grass.handled(world, block, x, y, z);
    }

    /** A plant of Forge's grass plant list, picked by weight, placed at the spot ({@code api/era/Grass}). */
    public static void plantGrassPlant(net.minecraft.world.World world, int x, int y, int z) {
        lazuli.loader.adapter.bridge125.api.era.Grass.plant(world, x, y, z);
    }

    /** Asked by a mod's bow as it shoots: whether a handler took the shot. */
    public static boolean onArrowLoose(ItemStack stack, net.minecraft.world.World world, PlayerEntity player,
            int heldTime) {
        for (IArrowLooseHandler handler : ARROW_LOOSE_HANDLERS) {
            if (handler.onArrowLoose(stack, world, player, heldTime)) {
                return true;
            }
        }
        return false;
    }
}
