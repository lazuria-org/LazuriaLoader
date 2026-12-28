package lazuria.mods.bridge125.api.era;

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
        return stack == null ? 0 : (Integer) lazuria.hooks.b173.Access.furnace_fuel_time(furnace, stack);
    }

    /** The same called statically, as Forge 1.2.5's furnace has it (IC2's generators ask it). */
    public static int fuelTime(net.minecraft.item.ItemStack stack) {
        return fuelTime(new net.minecraft.block.entity.FurnaceBlockEntity(), stack);
    }

    /**
     * Forge's chunk test of a block that may hold a block entity ({@code hasTileEntity(metadata)}), where Beta
     * tests for a block of its block entity class: such a block, unless it answers false for the metadata, or a
     * mod block of any class that answers true (Railcraft's tracks). Beta's own blocks answer as before.
     */
    public static boolean holds(Object block, net.minecraft.world.chunk.WorldChunk chunk, int x, int y, int z) {
        if (!(block instanceof net.minecraft.block.Block)) {
            return false;
        }
        int metadata = chunk.getBlockMetadataAt(x, y, z);
        return Blocks.hasTileEntity((net.minecraft.block.Block) block, metadata)
                && (block instanceof net.minecraft.block.BlockWithBlockEntity || Blocks.ownsTileEntity(block));
    }

    /**
     * The world's and the chunk's {@code setBlockEntityAt(x, y, z, entity)}: none for a null entity, as the
     * patched chunk takes none; in a chunk of another class whose own {@code setBlockEntityAt} tests Beta's
     * has-block-entity table (StationAPI's flattened chunk), a block that {@link #holds} one but is absent
     * from the table gets its block entity as Beta's chunk places it; else the chunk's own.
     */
    @SuppressWarnings("unchecked")
    public static void setAt(net.minecraft.world.chunk.WorldChunk chunk, int x, int y, int z, BlockEntity entity) {
        if (entity == null) {
            return;
        }
        if (given || era125(chunk.getBlockAt(x, y, z))) {
            succeeds(chunk.blockEntities.get(new net.minecraft.util.math.BlockPos(x, y, z)), entity);
        }
        if (chunk.getClass() != net.minecraft.world.chunk.WorldChunk.class) {
            int id = chunk.getBlockAt(x, y, z);
            boolean[] table = net.minecraft.block.Block.HAS_BLOCK_ENTITY;
            if (id > 0 && id < table.length && !table[id] && id < net.minecraft.block.Block.BY_ID.length
                    && holds(net.minecraft.block.Block.BY_ID[id], chunk, x, y, z)) {
                entity.world = chunk.world;
                entity.x = chunk.chunkX * 16 + x;
                entity.y = y;
                entity.z = chunk.chunkZ * 16 + z;
                entity.cancelRemoval();
                chunk.blockEntities.put(new net.minecraft.util.math.BlockPos(x, y, z), entity);
                return;
            }
        }
        chunk.setBlockEntityAt(x, y, z, entity);
    }

    /**
     * The one a block entity takes the place of ends, as Forge's chunk ends it, and its end leaves the new one there
     * ({@link #cleaned}). Beta goes on ticking it: Thaumcraft's portable hole sets its block, which makes a hole of
     * nothing, and puts its own hole there; the first one put air in the wall after 200 ticks.
     */
    static void succeeds(Object before, BlockEntity entity) {
        if (before != null && before != entity) {
            ((BlockEntity) before).markRemoved();
        }
        STANDING.add(entity);
    }

    /** Whether a 1.2.5 mod is giving the world a block entity itself ({@link #place}). */
    private static boolean given;
    /** Those that stand since {@link #placedInTick}. */
    private static final java.util.Set<Object> STANDING = java.util.Collections.newSetFromMap(
            new java.util.WeakHashMap<>());

    /**
     * 1.2.5's {@code World.setBlockTileEntity} called by a mod: Beta's, and the block entity stands at once whatever
     * the block, also while others tick. A frame motor so gives a chest it carried its items back.
     */
    public static void place(net.minecraft.world.World world, int x, int y, int z, BlockEntity entity) {
        if (entity == null) {
            return;
        }
        boolean outer = given;
        given = true;
        try {
            world.setBlockEntity(x, y, z, entity);
        } finally {
            given = outer;
        }
    }

    /**
     * The world was given a block entity while others tick, and Beta keeps it aside ({@code waiting}) until they
     * have: a 1.2.5 block's, or one a 1.2.5 mod gives, goes to its chunk at once too, and those it takes the place of
     * end, as Forge's world does.
     */
    public static void placedInTick(net.minecraft.world.World world, java.util.List<?> waiting, int x, int y, int z,
            BlockEntity entity) {
        if (!given && !era125(world.getBlock(x, y, z))) {
            return;
        }
        for (Object each : waiting) {
            BlockEntity other = (BlockEntity) each;
            if (other != entity && other.x == x && other.y == y && other.z == z) {
                other.markRemoved();
            }
        }
        net.minecraft.world.chunk.WorldChunk chunk = world.getChunkAt(x >> 4, z >> 4);
        setAt(chunk, x & 15, y, z & 15, entity);
    }

    /**
     * The world takes a block entity away while others tick, and Beta tells it alone: its chunk lets it go once it says it
     * is removed. Forge's takes it out of the chunk there and then. BuildCraft's landmark never says so, for its own
     * method leaves the game's out: it stayed in its chunk under the stone a filler had laid there, and was saved.
     */
    public static void removedInTick(BlockEntity entity, net.minecraft.world.World world, int x, int y, int z) {
        if (CodeSources.translated(entity.getClass())) {
            world.getChunkAt(x >> 4, z >> 4).removeBlockEntityAt(x & 15, y, z & 15); // which tells it too
        } else {
            entity.markRemoved();
        }
    }

    private static boolean era125(int id) {
        return id > 0 && id < net.minecraft.block.Block.BY_ID.length
                && RandomTicks.isEra125(net.minecraft.block.Block.BY_ID[id]);
    }

    /**
     * The tick's end takes a removed block entity out of its chunk: not the one {@link #placedInTick} put
     * there since, as Forge's {@code cleanChunkBlockTileEntity} leaves it.
     */
    public static void cleaned(net.minecraft.world.chunk.WorldChunk chunk, int x, int y, int z) {
        Object held = chunk.blockEntities.get(new net.minecraft.util.math.BlockPos(x, y, z));
        if (held == null || ((BlockEntity) held).isRemoved() || !STANDING.contains(held)) {
            chunk.removeBlockEntityAt(x, y, z);
        }
    }

    /** Beta's chunk asks for a missing block entity of a block with one: not where its {@code hasTileEntity} says no. */
    public static boolean has(boolean beta, net.minecraft.world.chunk.WorldChunk chunk, int x, int y, int z) {
        if (!beta) {
            return false;
        }
        net.minecraft.block.Block block = net.minecraft.block.Block.BY_ID[chunk.getBlockAt(x, y, z)];
        return Blocks.hasTileEntity(block, chunk.getBlockMetadataAt(x, y, z));
    }
}
