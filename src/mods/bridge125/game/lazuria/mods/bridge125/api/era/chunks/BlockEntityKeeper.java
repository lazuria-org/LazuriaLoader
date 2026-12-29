package lazuria.mods.bridge125.api.era.chunks;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import lazuria.mods.bridge125.api.BetaBlocks;
import lazuria.mods.bridge125.api.era.Blocks;
import lazuria.mods.bridge125.api.era.CodeSources;
import net.minecraft.block.Block;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/** A 1.2.5 block's block entity comes and goes with the block, as Forge's chunk keeps it ({@code BlockEntityOverrides}). */
public final class BlockEntityKeeper {
    /** The class that declares a block class's own method of that name, by its internal name: {@code <class>#<name>}. */
    private static final Map<String, String> DECLARED = new ConcurrentHashMap<>();
    private static List<Field> worldLists;

    /**
     * A block told it was added ({@code BlockEntityOverrides}), at the end of the {@code onAdded} of {@code owner}: once
     * the block's own is done, a block entity it did not make is made, as Forge's chunk makes it. Left to Beta it came
     * only when something looked at the place, and a machine set by another block stood idle until then. One that a block of
     * another mod left there goes: IC2 takes what it finds for its own, and failed on a block breaker's with its cable laid.
     */
    public static void added(Block block, World world, int x, int y, int z, String owner, String name) {
        BetaBlocks.stood(world, x, y, z);
        if (world.isMultiplayer || !ends(block, world, x, y, z, owner, name) || world.getBlock(x, y, z) != block.id) {
            return;
        }
        Object there = world.getChunkAt(x >> 4, z >> 4).blockEntities.get(new BlockPos(x & 15, y, z & 15));
        boolean left = there != null && foreign(there.getClass(), block.getClass());
        if (!left && (there != null || waiting(world, x, y, z))) {
            return;
        }
        BlockEntity entity = Blocks.tileEntity(block, world.getBlockMetadata(x, y, z));
        if (left && (entity == null || !foreign(there.getClass(), entity.getClass()))) {
            return; // a block may hold what another mod, or the game, made
        }
        if (entity != null) {
            if (left) {
                world.removeBlockEntity(x, y, z);
            }
            Blocks.keepsOne();
            world.setBlockEntity(x, y, z, entity);
        }
    }

    /**
     * A block told it was replaced, at the end of the {@code onRemoved} of {@code owner}: once the block's own is done,
     * its block entity goes, as Forge's chunk removes it. An override that leaves that out (every IC2 machine and
     * cable) kept its block entity on Beta, unseen: a burnt cable went on carrying energy.
     */
    public static void replaced(Block block, World world, int x, int y, int z, String owner, String name) {
        if (ends(block, world, x, y, z, owner, name) && holds(world, x, y, z)) {
            world.removeBlockEntity(x, y, z);
        }
    }

    /** Whether a 1.2.5 block with a block entity there is through with its method: a {@code super} call ends first. */
    private static boolean ends(Block block, World world, int x, int y, int z, String owner, String name) {
        return Blocks.hasTileEntity(block, world.getBlockMetadata(x, y, z))
                && DECLARED.computeIfAbsent(block.getClass().getName() + "#" + name,
                        key -> declaring(block.getClass(), name)).equals(owner)
                && CodeSources.translated(block.getClass());
    }

    /** Whether the two come of different archives. */
    private static boolean foreign(Class<?> type, Class<?> other) {
        java.security.CodeSource own = type.getProtectionDomain().getCodeSource();
        java.security.CodeSource its = other.getProtectionDomain().getCodeSource();
        return own != null && its != null && own.getLocation() != null && !own.getLocation().equals(its.getLocation());
    }

    private static boolean holds(World world, int x, int y, int z) {
        return world.getChunkAt(x >> 4, z >> 4).blockEntities.containsKey(
                new BlockPos(x & 15, y, z & 15));
    }

    /** Whether one made while the world's block entities tick waits there: Beta gives it to its chunk after the tick. */
    private static synchronized boolean waiting(World world, int x, int y, int z) {
        if (worldLists == null) {
            worldLists = new ArrayList<>();
            for (Field field : World.class.getDeclaredFields()) {
                if (field.getType() == List.class && !Modifier.isStatic(field.getModifiers())) {
                    field.setAccessible(true);
                    worldLists.add(field);
                }
            }
        }
        try {
            for (Field field : worldLists) {
                for (Object o : (List<?>) field.get(world)) {
                    if (!(o instanceof BlockEntity)) {
                        break; // a list of something else
                    }
                    BlockEntity entity = (BlockEntity) o;
                    if (entity.x == x && entity.y == y && entity.z == z && !entity.isRemoved()) {
                        return true;
                    }
                }
            }
        } catch (IllegalAccessException error) {
            throw new IllegalStateException(error);
        }
        return false;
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

    private BlockEntityKeeper() {
    }
}
