package lazuria.mods.bridge125.api.era;

import java.lang.reflect.Method;
import lazuria.mods.bridge125.api.era.drops.Fortune;
import lazuria.mods.bridge125.api.forge.IConnectRedstone;
import lazuria.mods.bridge125.api.forge.ISpecialResistance;
import net.minecraft.block.Block;
import net.minecraft.block.BlockWithBlockEntity;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.Entity;
import net.minecraft.world.World;
import net.minecraft.world.WorldView;

/**
 * Forge 1.2.5's block members Beta lacks: which side of a block is solid, and the block entity a
 * block makes for a metadata value. A mod block's override of the Forge method is called; else
 * Forge's default runs on Beta's own members. {@code ...Super} is a mod's {@code super} call, which
 * gets the default.
 */
public final class Blocks {
    private static final Overrides SOLID_ON_SIDE = new Overrides("isBlockSolidOnSide", World.class, int.class,
            int.class, int.class, int.class);
    private static final Overrides NORMAL_CUBE = new Overrides("isBlockNormalCube", World.class, int.class, int.class,
            int.class);
    private static final Overrides REPLACEABLE = new Overrides("isBlockReplaceable", World.class, int.class,
            int.class, int.class);
    private static final Overrides TILE_ENTITY = new Overrides("getTileEntity", int.class);
    private static final Overrides HAS_TILE_ENTITY = new Overrides("hasTileEntity", int.class);
    private static final Overrides BLOCK_ENTITY = new Overrides("getBlockEntity", int.class);

    private Blocks() {
    }

    /**
     * {@code World.canPlace}'s read of the block in the way: no block (0) where that block's class answers
     * Forge's {@code isBlockReplaceable} with true, else its id.
     */
    public static int placedOver(World world, int x, int y, int z) {
        int id = world.getBlock(x, y, z);
        Block block = id > 0 && id < Block.BY_ID.length ? Block.BY_ID[id] : null;
        return block != null && replaceable(block, world, x, y, z) ? 0 : id;
    }

    /** Forge's {@code Block.isBlockReplaceable(world, x, y, z)}: the block's override, else Forge's default, false. */
    public static boolean replaceable(Block block, World world, int x, int y, int z) {
        Method own = REPLACEABLE.of(block);
        return own != null && (Boolean) Overrides.call(own, block, world, x, y, z);
    }

    public static boolean replaceableSuper(Block block, World world, int x, int y, int z) {
        return false;
    }

    /** Forge's {@code World.isBlockSolidOnSide}: no block is solid nowhere, else the block answers. */
    public static boolean solidOnSide(World world, int x, int y, int z, int side) {
        Block block = Block.BY_ID[world.getBlock(x, y, z)];
        return block != null && solidOnSide(block, world, x, y, z, side);
    }

    public static boolean solidOnSide(Block block, World world, int x, int y, int z, int side) {
        Method own = SOLID_ON_SIDE.of(block);
        return own != null ? (Boolean) Overrides.call(own, block, world, x, y, z, side)
                : solidOnSideSuper(block, world, x, y, z, side);
    }

    /**
     * A block's resistance to an explosion centred at {@code (cx, cy, cz)}: a Forge
     * {@code ISpecialResistance} block answers for its place, any other block as on Beta
     * ({@code Explosion.damageEntities}).
     */
    public static float blastResistance(Block block, Entity source, World world, int x, int y, int z,
            double cx, double cy, double cz) {
        if (block instanceof ISpecialResistance) {
            return ((ISpecialResistance) block).getSpecialExplosionResistance(world, x, y, z, cx, cy, cz, source);
        }
        return block.getBlastResistance(source);
    }

    /**
     * Whether redstone wire turns to the block at a place, as Forge 1.2.5 asks before Beta's own
     * test: a Forge {@code IConnectRedstone} block (not wire, air or a repeater) answers 1 or 0;
     * -1 leaves the answer to Beta ({@code RedstoneWireBlock.shouldConnectTo}).
     */
    public static int connects(WorldView view, int x, int y, int z, int side) {
        int id = view.getBlock(x, y, z);
        Block block = Block.BY_ID[id];
        if (id == 0 || block == Block.REDSTONE_WIRE || block == Block.REPEATER || block == Block.POWERED_REPEATER
                || !(block instanceof IConnectRedstone)) {
            return -1;
        }
        return ((IConnectRedstone) block).canConnectRedstone(view, x, y, z, side) ? 1 : 0;
    }

    /**
     * Beta's {@code world.isSolidBlock(qx, qy, qz)} in a method of the block at {@code x, y, z} that
     * Forge asks about the neighbour's side facing it ({@code SolidSites}): a neighbour whose class
     * answers {@code isBlockSolidOnSide} decides for that side; any other answers as on Beta. A torch asks
     * about its ground in a method that takes the ground's own place, so there the side is the ground's top.
     */
    public static boolean solidFacing(World world, int qx, int qy, int qz, int x, int y, int z) {
        Block block = Block.BY_ID[world.getBlock(qx, qy, qz)];
        int side = x == qx && y == qy && z == qz ? 1 : side(x - qx, y - qy, z - qz);
        if (block == null || side < 0 || SOLID_ON_SIDE.of(block) == null) {
            return world.isSolidBlock(qx, qy, qz);
        }
        return (Boolean) Overrides.call(SOLID_ON_SIDE.of(block), block, world, qx, qy, qz, side);
    }

    /** Forge's side number of a step to a neighbour: 0 down, 1 up, 2 north, 3 south, 4 west, 5 east; else -1. */
    private static int side(int dx, int dy, int dz) {
        if (Math.abs(dx) + Math.abs(dy) + Math.abs(dz) != 1) {
            return -1;
        }
        return dy != 0 ? (dy > 0 ? 1 : 0) : dz != 0 ? (dz > 0 ? 3 : 2) : dx > 0 ? 5 : 4;
    }

    /**
     * Forge's {@code World.isBlockNormalCube(x, y, z)}, asked first by Beta's {@code World.isSolidBlock}
     * ({@code PlacementSites}): 1 or 0 for a block whose class overrides {@code isBlockNormalCube}, else -1,
     * which leaves the answer to Beta.
     */
    public static int normalCube(World world, int x, int y, int z) {
        int id = world.getBlock(x, y, z);
        Block block = id > 0 && id < Block.BY_ID.length ? Block.BY_ID[id] : null;
        Method own = block == null ? null : NORMAL_CUBE.of(block);
        return own == null ? -1 : (Boolean) Overrides.call(own, block, world, x, y, z) ? 1 : 0;
    }

    private static final Overrides GEN_MINEABLE = new Overrides("isGenMineableReplaceable", World.class, int.class,
            int.class, int.class);

    /**
     * Forge's {@code Block.isGenMineableReplaceable(world, x, y, z)}, whether an ore vein may replace the
     * block: the block's override, else Forge's default, stone only, as Beta's ore veins replace.
     */
    public static boolean genMineable(Block block, World world, int x, int y, int z) {
        Method own = GEN_MINEABLE.of(block);
        return own != null ? (Boolean) Overrides.call(own, block, world, x, y, z)
                : genMineableSuper(block, world, x, y, z);
    }

    public static boolean genMineableSuper(Block block, World world, int x, int y, int z) {
        return block.id == Block.STONE.id;
    }

    /** Forge's default: the block is a normal cube there. */
    public static boolean solidOnSideSuper(Block block, World world, int x, int y, int z, int side) {
        Method own = NORMAL_CUBE.of(block);
        return own != null ? (Boolean) Overrides.call(own, block, world, x, y, z)
                : block.material.isSolidBlocking() && block.isCube();
    }

    /** Forge's {@code Block.hasTileEntity(metadata)}: the block's override, else whether Beta gives it a block entity. */
    public static boolean hasTileEntity(Block block, int metadata) {
        Method own = HAS_TILE_ENTITY.of(block);
        return own != null ? (Boolean) Overrides.call(own, block, metadata) : hasTileEntitySuper(block, metadata);
    }

    private static final Overrides FENCE = new Overrides("m_58840991", net.minecraft.world.WorldView.class, int.class,
            int.class, int.class);

    /**
     * A fence's drawing reads a neighbour: the fence's own id where the fence drawn answers 1.2.5's
     * {@code canConnectFenceTo} there with true (Railcraft's fence joins its posts), else the block there.
     */
    public static int fenceNeighbor(net.minecraft.world.WorldView view, int x, int y, int z, Block fence) {
        Method own = FENCE.of(fence);
        return own != null && (Boolean) Overrides.call(own, fence, view, x, y, z) ? fence.id : view.getBlock(x, y, z);
    }

    /** Whether a block's class answers Forge's {@code hasTileEntity} itself. */
    static boolean ownsTileEntity(Object block) {
        return HAS_TILE_ENTITY.of(block) != null;
    }

    public static boolean hasTileEntitySuper(Block block, int metadata) {
        return Block.HAS_BLOCK_ENTITY[block.id];
    }

    /** Forge's {@code Block.getTileEntity(metadata)}: a block with a block entity makes one, else none. */
    public static BlockEntity tileEntity(Block block, int metadata) {
        Method own = TILE_ENTITY.of(block);
        return own != null ? (BlockEntity) Overrides.call(own, block, metadata) : tileEntitySuper(block, metadata);
    }

    public static BlockEntity tileEntitySuper(Block block, int metadata) {
        return block instanceof BlockWithBlockEntity ? blockEntity((BlockWithBlockEntity) block, metadata) : null;
    }

    /**
     * Forge's {@code BlockContainer.getBlockEntity(metadata)}: the mod block's override, else Beta's
     * {@code createBlockEntity()}. Beta's {@code onAdded} asks here too while 1.2.5 mods are installed,
     * so the block entity of a placed block knows its metadata as in Forge.
     */
    public static BlockEntity blockEntity(BlockWithBlockEntity block, int metadata) {
        Method own = BLOCK_ENTITY.of(block);
        return own != null ? (BlockEntity) Overrides.call(own, block, metadata) : block.createBlockEntity();
    }

    public static BlockEntity blockEntitySuper(BlockWithBlockEntity block, int metadata) {
        return block.createBlockEntity();
    }

    private static final Overrides FIRE_SOURCE = new Overrides("isFireSource", World.class, int.class, int.class,
            int.class, int.class, int.class);

    /**
     * Fire's read of the block under it, which Beta compares with netherrack to keep the fire burning
     * ({@code CallSites}): a block whose class answers Forge's {@code isFireSource(world, x, y, z, metadata, up)}
     * reads as netherrack when it answers true, as Forge's fire asks it; any other block reads as itself.
     */
    public static int fireBase(World world, int x, int y, int z) {
        int id = world.getBlock(x, y, z);
        Block block = id > 0 && id < Block.BY_ID.length ? Block.BY_ID[id] : null;
        Method own = block == null ? null : FIRE_SOURCE.of(block);
        if (own == null) {
            return id;
        }
        boolean source = (Boolean) Overrides.call(own, block, world, x, y, z, world.getBlockMetadata(x, y, z), 1);
        return source ? Block.NETHERRACK.id : id;
    }

    private static final Overrides AIR = new Overrides("isAirBlock", World.class, int.class, int.class, int.class);

    /** A mod's call of Forge's {@code Block.isAirBlock(world, x, y, z)}: the block's override, else false. */
    public static boolean airBlock(Block block, World world, int x, int y, int z) {
        Method own = AIR.of(block);
        return own != null && (Boolean) Overrides.call(own, block, world, x, y, z);
    }

    public static boolean airBlockSuper(Block block, World world, int x, int y, int z) {
        return false;
    }

    /**
     * A mod's call of Forge's {@code Block.isBlockNormalCube(world, x, y, z)}: the block's override, else Forge's
     * default, a solid material's full cube.
     */
    public static boolean normalCubeAt(Block block, World world, int x, int y, int z) {
        Method own = NORMAL_CUBE.of(block);
        return own != null ? (Boolean) Overrides.call(own, block, world, x, y, z)
                : normalCubeAtSuper(block, world, x, y, z);
    }

    public static boolean normalCubeAtSuper(Block block, World world, int x, int y, int z) {
        return block.material.isSolidBlocking() && block.isCube();
    }

    /** 1.2.5's {@code IBlockAccess.isAirBlock}: no block there, as Beta's {@code World.isAir} answers. */
    public static boolean isAir(net.minecraft.world.WorldView view, int x, int y, int z) {
        Method own = VIEW_AIR.of(view); // a mod's own view of the world (RedPower's moving frames)
        return own != null ? (Boolean) Overrides.call(own, view, x, y, z) : view.getBlock(x, y, z) == 0;
    }

    private static final Overrides VIEW_AIR = new Overrides("m_64558657", int.class, int.class, int.class);

    public static boolean isAirSuper(net.minecraft.world.WorldView view, int x, int y, int z) {
        return view.getBlock(x, y, z) == 0;
    }

    /**
     * 1.2.5's {@code dropBlockAsItem(world, x, y, z, metadata, fortune)}: Beta's drop, or with a fortune the
     * stacks 1.2.5's rules give ({@link Fortune}).
     */
    public static void dropItems(Block block, World world, int x, int y, int z, int metadata, int fortune) {
        dropItems(block, world, x, y, z, metadata, 1.0F, fortune);
    }

    public static void dropItemsSuper(Block block, World world, int x, int y, int z, int metadata, int fortune) {
        dropItemsSuper(block, world, x, y, z, metadata, 1.0F, fortune);
    }

    /** 1.2.5's {@code dropBlockAsItemWithChance(..., chance, fortune)}: Beta's, as above. */
    public static void dropItems(Block block, World world, int x, int y, int z, int metadata, float chance,
            int fortune) {
        if (fortune > 0 && Drops.rolls(block)) {
            Drops.dropAll(block, world, x, y, z, metadata, chance, fortune);
        } else {
            block.dropItems(world, x, y, z, metadata, chance);
        }
    }

    /**
     * 1.2.5's {@code idDropped(metadata, random, fortune)}: Beta's {@code getDropItem(metadata, random)},
     * which a 1.2.5 block's own override answers ({@code OverrideAdapters}); a fortune counts as 1.2.5 counts it.
     */
    public static int dropId(Block block, int metadata, java.util.Random random, int fortune) {
        return Fortune.item(block, metadata, random, fortune);
    }

    /** A {@code super} call: 1.2.5's default, the block's own id. */
    public static int dropIdSuper(Block block, int metadata, java.util.Random random, int fortune) {
        return block.id;
    }

    /**
     * A mod block's {@code super} call: Forge's default, the stacks of {@code getBlockDropped}. Beta's
     * {@code dropItems} would call the mod's own 1.2.5 method again ({@code OverrideAdapters}).
     */
    public static void dropItemsSuper(Block block, World world, int x, int y, int z, int metadata, float chance,
            int fortune) {
        if (fortune != 0) {
            dropItems(block, world, x, y, z, metadata, chance, fortune);
        }
        Drops.dropAll(block, world, x, y, z, metadata, chance);
    }

    /** {@code onAdded}'s block entity: the one for the metadata at the place. */
    public static BlockEntity placed(BlockWithBlockEntity block, World world, int x, int y, int z) {
        MADE.set(Boolean.TRUE);
        return blockEntity(block, world.getBlockMetadata(x, y, z));
    }

    /** Beta's {@code onAdded} sets the block entity it made, if any ({@code ForgeSites}). */
    public static void setPlaced(World world, int x, int y, int z, BlockEntity entity) {
        if (entity != null) {
            world.setBlockEntity(x, y, z, entity);
        }
    }

    /** Whether Beta's {@code onAdded} made a block entity since {@link #chunkAdded} asked. */
    private static final ThreadLocal<Boolean> MADE = new ThreadLocal<>();

    /**
     * A chunk asked for the missing block entity of a block with one: Beta asks the block's {@code onAdded};
     * where a mod block's own {@code onAdded} makes none (Forestry's engine makes none in a network world), the
     * block entity is made as Forge's chunk makes it, through {@code getBlockEntity(metadata)}, the block's
     * override or its plain one.
     */
    public static void chunkAdded(BlockWithBlockEntity block, World world, int x, int y, int z) {
        Boolean outer = MADE.get(); // a block's onAdded may add another block, whose chunk asks in turn
        MADE.set(Boolean.FALSE);
        try {
            block.onAdded(world, x, y, z);
            if (!Boolean.TRUE.equals(MADE.get())) {
                BlockEntity entity = placed(block, world, x, y, z);
                if (entity != null) {
                    world.setBlockEntity(x, y, z, entity);
                }
            }
        } finally {
            if (outer == null) {
                MADE.remove();
            } else {
                MADE.set(outer);
            }
        }
    }

    /** The class that declares a block class's own {@code onRemoved}, by its internal name. */
    private static final java.util.Map<Class<?>, String> REMOVES = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * A block told it was replaced ({@code RemovalOverrides}), at the end of the {@code onRemoved} of {@code owner}:
     * once the block's own is done (its {@code super} calls end here first), its block entity goes, as Forge's chunk
     * removes it. An override that leaves that out (every IC2 machine and cable) kept its block entity on Beta,
     * unseen: a burnt cable went on carrying energy.
     */
    public static void replaced(Block block, World world, int x, int y, int z, String owner, String name) {
        if (!hasTileEntity(block, world.getBlockMetadata(x, y, z))
                || !REMOVES.computeIfAbsent(block.getClass(), type -> declaring(type, name)).equals(owner)
                || !CodeSources.translated(block.getClass())) {
            return;
        }
        if (world.getChunkAt(x >> 4, z >> 4).blockEntities.containsKey(
                new net.minecraft.util.math.BlockPos(x & 15, y, z & 15))) {
            world.removeBlockEntity(x, y, z);
        }
    }

    private static String declaring(Class<?> type, String name) {
        for (Class<?> at = type; at != null; at = at.getSuperclass()) {
            try {
                at.getDeclaredMethod(name, World.class, int.class, int.class, int.class);
                return at.getName().replace('.', '/');
            } catch (NoSuchMethodException none) {
                // a parent declares it
            }
        }
        return "";
    }
}
