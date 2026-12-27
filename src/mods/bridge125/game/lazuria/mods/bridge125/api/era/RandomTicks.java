package lazuria.mods.bridge125.api.era;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Random;
import java.util.Set;
import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;

/**
 * Random block ticks at 1.2.5's rate for 1.2.5's blocks (rule {@code bridge125.random-ticks}). Beta's
 * {@code World.tickChunks} ticks 80 random places of each active chunk, 16 by 128 by 16 blocks, a tick: 80 in
 * 32768 a block. 1.2.5's ticks 3 random places of each 16-block section that holds a random-ticking block: 3 in
 * 4096 a block, 0.3 times Beta's. So a 1.2.5 block Beta's loop picks (a mod's, or a 1.2.5 game block the bridge
 * builds) takes the tick 3 times in 10: a Forestry sapling grows, a Thaumcraft taint spreads and a 1.2.5 vine
 * climbs as often as on 1.2.5. The draw is this class's own, so Beta's world random and its own blocks' ticks are
 * as without the bridge. 1.2.5 ticks the chunks within 7 of a player, Beta within 9: a 1.2.5 block 8 or 9 chunks
 * from each player takes none.
 */
public final class RandomTicks {
    private static final Set<Block> ERA125 = Collections.synchronizedSet(
            Collections.newSetFromMap(new IdentityHashMap<Block, Boolean>()));
    private static final Random THIN = new Random();

    private RandomTicks() {
    }

    /** Notes a block a 1.2.5 mod or the bridge's 1.2.5 game made. */
    public static void era125(Block block) {
        ERA125.add(block);
    }

    /** Whether a 1.2.5 mod or the bridge's 1.2.5 game made the block. */
    public static boolean isEra125(Block block) {
        return block != null && ERA125.contains(block);
    }

    /** Beta's random tick of the block at the place, at 1.2.5's rate when it is a 1.2.5 block. */
    public static void tick(Block block, World world, int x, int y, int z, Random random) {
        if (ERA125.contains(block) && (THIN.nextInt(10) >= 3 || !nearPlayer(world, x >> 4, z >> 4))) {
            return;
        }
        block.tick(world, x, y, z, random);
    }

    /** Whether the chunk is within 7 chunks of a player on each axis, as 1.2.5's ticking chunks are. */
    private static boolean nearPlayer(World world, int chunkX, int chunkZ) {
        for (Object each : world.players) {
            Entity player = (Entity) each;
            if (Math.abs(MathHelper.floor(player.x / 16.0) - chunkX) <= 7
                    && Math.abs(MathHelper.floor(player.z / 16.0) - chunkZ) <= 7) {
                return true;
            }
        }
        return false;
    }
}
