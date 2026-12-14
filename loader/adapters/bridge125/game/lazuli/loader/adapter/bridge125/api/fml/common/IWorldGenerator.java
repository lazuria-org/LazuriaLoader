package lazuli.loader.adapter.bridge125.api.fml.common;

import java.util.Random;

/**
 * Forge ModLoader's world generator ({@link FMLCommonHandler#registerWorldGenerator}): told of each chunk Beta
 * populated, with the world, the chunk's generator and the world's chunk source as its data.
 */
public interface IWorldGenerator {
    void generate(Random random, int chunkX, int chunkZ, Object... data);
}
