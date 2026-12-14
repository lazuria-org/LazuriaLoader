package lazuli.loader.adapter.bridge125.api.era;

import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.biome.source.BiomeSource;
import net.minecraft.world.chunk.WorldChunk;

/**
 * 1.2.5's biome numbers and a chunk's biomes on Beta, whose biomes have no number and whose chunks keep
 * none: Beta computes a column's biome from its temperature and rainfall each time.
 *
 * <p>A biome both versions have takes its 1.2.5 number (plains 1, desert 2, forest 4, taiga 5, swampland
 * 6, the nether 8, the sky 9), so a mod's test against 1.2.5's constants holds. A biome only Beta has
 * takes a number after 1.2.5's last (jungle hills, 22): rainforest 23, seasonal forest 24, savanna 25,
 * shrubland 26, ice desert 27, tundra 28. A number a mod sets on a biome is kept for it.
 */
public final class Biomes {
    private static final Map<Biome, Integer> IDS = new IdentityHashMap<>();

    static {
        Biome[] numbered = {Biome.PLAINS, Biome.DESERT, Biome.FOREST, Biome.TAIGA, Biome.SWAMPLAND, Biome.HELL,
            Biome.SKY, Biome.RAINFOREST, Biome.SEASONAL_FOREST, Biome.SAVANNA, Biome.SHRUBLAND, Biome.ICE_DESERT,
            Biome.TUNDRA};
        int[] ids = {1, 2, 4, 5, 6, 8, 9, 23, 24, 25, 26, 27, 28};
        for (int i = 0; i < ids.length; i++) {
            IDS.put(numbered[i], ids[i]);
        }
    }

    private Biomes() {
    }

    /** 1.2.5's {@code BiomeGenBase.biomeID}. */
    public static synchronized int id(Biome biome) {
        Integer id = IDS.get(biome);
        if (id == null) {
            throw new IllegalStateException("1.2.5 bridge: the biome " + biome.name + " has no 1.2.5 number");
        }
        return id;
    }

    public static synchronized void id(Biome biome, int id) {
        IDS.put(biome, id);
    }

    /** 1.2.5's {@code Chunk.getBiomeGenForWorldCoords(x, z, source)}: the biome of the chunk's column x, z. */
    public static Biome inChunk(WorldChunk chunk, int x, int z, BiomeSource source) {
        return source.getBiomes(chunk.chunkX * 16 + x, chunk.chunkZ * 16 + z, 1, 1)[0];
    }

    /** 1.2.5's {@code Chunk.getBiomeArray()}: each column's biome number, at {@code z * 16 + x}. */
    public static byte[] ofChunk(WorldChunk chunk) {
        Biome[] biomes = chunk.world.getBiomeSource().getBiomes(chunk.chunkX * 16, chunk.chunkZ * 16, 16, 16);
        byte[] out = new byte[256];
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                out[z << 4 | x] = (byte) id(biomes[x * 16 + z]);
            }
        }
        return out;
    }

    /** 1.2.5's {@code Chunk.setBiomeArray(biomes)}: Beta keeps no biome per column, so the game stops, naming it. */
    public static void setOfChunk(WorldChunk chunk, byte[] biomes) {
        throw new IllegalStateException("1.2.5 bridge: Beta 1.7.3 keeps no biome per column, so the biomes of the"
                + " chunk at " + chunk.chunkX + " " + chunk.chunkZ + " cannot change");
    }
}
