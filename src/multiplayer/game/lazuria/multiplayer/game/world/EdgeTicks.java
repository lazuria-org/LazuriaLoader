package lazuria.multiplayer.game.world;

import lazuria.multiplayer.game.modcode.SideSplit;
import net.minecraft.block.Block;
import net.minecraft.world.World;

/**
 * A mod block's random tick at the edge of the loaded chunks waits on a dedicated host (rule {@code chunks.edge-ticks}).
 * A single-player mod's block may change its neighbour and use what it just set: Better Than Wolves' cement sets itself
 * beside it, then writes to the new block's block entity. Single player loads the neighbour's chunk; a host answers a
 * chunk nobody loaded with the empty chunk, which loses the write, and the cement's null block entity stopped the
 * world. The game holds its scheduled ticks to places with every chunk within 8 blocks loaded; a mod block's random
 * tick is held to the same. The game's own blocks tick at the edge as on the official server.
 */
public final class EdgeTicks {
    private static final int REACH = 8;

    private EdgeTicks() {
    }

    /** The block to tick: {@code block}, or stone, whose tick does nothing, for a mod block at the edge. */
    public static Block at(Block block, World world, int x, int y, int z) {
        return world.isAreaLoaded(x - REACH, y - REACH, z - REACH, x + REACH, y + REACH, z + REACH)
                || !SideSplit.modBlock(block) ? block : Block.STONE;
    }
}
