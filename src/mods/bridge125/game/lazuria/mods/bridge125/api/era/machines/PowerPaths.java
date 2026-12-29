package lazuria.mods.bridge125.api.era.machines;

import java.util.Map;
import java.util.Set;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/** A foreign sink may never tell the power network it was removed. */
public final class PowerPaths {
    private PowerPaths() {
    }

    public static boolean connected(Map<?, ?> routes, Object source, BlockEntity target, Set<?> wires) {
        if (present(target)) {
            if (wires == null) {
                return true;
            }
            boolean intact = true;
            for (Object wire : wires) {
                if (!present((BlockEntity) wire)) {
                    intact = false;
                    break;
                }
            }
            if (intact) {
                return true;
            }
        }
        // The sender is walking the list. Leave it intact and force discovery on its next offer.
        routes.remove(source);
        return false;
    }

    private static boolean present(BlockEntity tile) {
        if (tile == null || tile.isRemoved()) {
            return false;
        }
        World world = tile.world;
        int x = tile.x >> 4;
        int z = tile.z >> 4;
        // Looking up a missing block entity through the world could recreate it or load its chunk.
        return world != null && world.getChunkSource().hasChunk(x, z)
                && world.getChunkAt(x, z).blockEntities.get(new BlockPos(tile.x & 15, tile.y, tile.z & 15)) == tile;
    }
}
