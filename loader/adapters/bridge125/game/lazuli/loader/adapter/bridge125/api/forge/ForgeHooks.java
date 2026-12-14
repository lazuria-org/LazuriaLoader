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
 * classes ({@link Harvest}), a stack's furnace burn time, and the crafting handlers told of a crafted
 * stack. A member missing here refuses the mod that calls it.
 */
public class ForgeHooks {
    static final List<ICraftingHandler> CRAFTING_HANDLERS = new ArrayList<>();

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

    /** Each crafting handler, in registration order, as Forge tells them of a stack taken from a grid. */
    public static void onTakenFromCrafting(PlayerEntity player, ItemStack stack, Inventory grid) {
        for (ICraftingHandler handler : CRAFTING_HANDLERS) {
            handler.onTakenFromCrafting(player, stack, grid);
        }
    }
}
