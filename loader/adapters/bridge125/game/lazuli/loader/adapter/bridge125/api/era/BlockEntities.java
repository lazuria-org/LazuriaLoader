package lazuli.loader.adapter.bridge125.api.era;

import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.ChestBlockEntity;

/**
 * 1.2.5's block entity members Beta lacks, where Beta keeps no state for them. A 1.2.5 block entity
 * caches its block and metadata, and a chest its neighbours and the players looking into it; Beta's
 * read the world each time and count no viewers.
 */
public final class BlockEntities {
    private BlockEntities() {
    }

    /** 1.2.5's {@code updateContainingBlockInfo()}: forgets the cached block; Beta caches none. */
    public static void forgetBlock(BlockEntity entity) {
    }

    public static void forgetBlockSuper(BlockEntity entity) {
    }

    /** 1.2.5's {@code checkForAdjacentChests()}: finds the chest's neighbours; Beta's chest finds them as drawn. */
    public static void findNeighbours(ChestBlockEntity chest) {
    }

    public static void findNeighboursSuper(ChestBlockEntity chest) {
    }

    /**
     * 1.2.5's {@code numUsingPlayers} of a chest: Beta counts none. In single player the only player
     * is the one acting, who has no chest open meanwhile, so 1.2.5 would count none as well.
     */
    public static int viewers(ChestBlockEntity chest) {
        return 0;
    }

    /** 1.2.5's {@code receiveClientEvent(a, b)} under its intermediary name, which a mod block entity keeps. */
    private static final Overrides EVENT = new Overrides("m_76734513", int.class, int.class);

    /**
     * A block event at a block with a block entity (Beta's {@code World.playNoteAt}): the block entity's
     * 1.2.5 {@code receiveClientEvent}, when a mod class declares it, as 1.2.5's block container does.
     */
    public static void event(BlockEntity entity, int a, int b) {
        java.lang.reflect.Method own = entity == null ? null : EVENT.of(entity);
        if (own != null) {
            Overrides.call(own, entity, a, b);
        }
    }

    private static final Overrides CHUNK_UNLOAD = new Overrides("onChunkUnload");

    /**
     * Forge's {@code TileEntity.onChunkUnload()}: the block entity's override, which Forge calls for each
     * block entity of a chunk as the chunk unloads ({@code ForgeEvents.chunkUnloaded}); Forge's default does nothing.
     */
    public static void chunkUnload(BlockEntity entity) {
        java.lang.reflect.Method own = CHUNK_UNLOAD.of(entity);
        if (own != null) {
            Overrides.call(own, entity);
        }
    }

    public static void chunkUnloadSuper(BlockEntity entity) {
    }

    /** 1.2.5's {@code TileEntityFurnace.getItemBurnTime(stack)}, private on Beta: Beta's burn time, mods' fuel too. */
    public static int fuelTime(net.minecraft.block.entity.FurnaceBlockEntity furnace,
            net.minecraft.item.ItemStack stack) {
        return stack == null ? 0 : (Integer) lazuli.loader.hooks.b173.Access.furnace_fuel_time(furnace, stack);
    }

    /** The same called statically, as Forge 1.2.5's furnace has it (IC2's generators ask it). */
    public static int fuelTime(net.minecraft.item.ItemStack stack) {
        return fuelTime(new net.minecraft.block.entity.FurnaceBlockEntity(), stack);
    }
}
