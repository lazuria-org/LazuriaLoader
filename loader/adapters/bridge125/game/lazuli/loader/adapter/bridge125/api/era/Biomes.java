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
 * shrubland 26, ice desert 27, tundra 28. A number a mod sets on a biome is kept for it. A biome another Beta
 * mod adds (a classic or StationAPI mod's) stands as a biome 1.2.5 never knew, as a 1.2.5 mod's biome added after
 * it: the next number from 29, in the order the 1.2.5 mods first ask for one.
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
            int next = FIRST_ADDED;
            while (IDS.containsValue(next)) {
                next++;
            }
            if (next > 255) {
                throw new IllegalStateException("1.2.5 bridge: the biome " + biome.name + " has no 1.2.5 number:"
                        + " 1.2.5's biome numbers end at 255");
            }
            IDS.put(biome, next);
            id = next;
        }
        return id;
    }

    /** The first number of a biome another Beta mod adds: after Beta's own (tundra, 28). */
    private static final int FIRST_ADDED = 29;

    public static synchronized void id(Biome biome, int id) {
        IDS.put(biome, id);
    }

    /** 1.2.5's numbers of its biomes Beta has none of, by their 1.2.5 field (ocean is {@code b}, 0). */
    private static final String ABSENT = "b0 e3 i7 l10 m11 n12 o13 p14 q15 r16 s17 t18 u19 v20 w21 x22";

    /** The 1.2.5-only biomes built so far, by their 1.2.5 field: one object each, as 1.2.5 has. */
    private static final Map<String, Biome> ABSENT_BUILT = new java.util.HashMap<>();

    /**
     * A 1.2.5-only biome (the jungle) a mod reads to compare with the biome at a place: a biome of its 1.2.5
     * number that Beta's worlds never hold, so the comparison is false as nowhere on Beta is that biome.
     */
    static synchronized Biome absent(String field) {
        Biome built = ABSENT_BUILT.get(field);
        if (built != null) {
            return built;
        }
        Biome biome = new Biome() {
        };
        for (String entry : ABSENT.split(" ")) {
            if (entry.substring(0, 1).equals(field)) {
                IDS.put(biome, Integer.parseInt(entry.substring(1)));
            }
        }
        biome.name = "1.2.5 " + field;
        ABSENT_BUILT.put(field, biome);
        if (list != null && IDS.get(biome) != null) {
            list[IDS.get(biome)] = biome;
        }
        return biome;
    }

    /** 1.2.5's {@code BiomeGenBase.biomeList}, built once it is first read. */
    private static Biome[] list;

    /**
     * 1.2.5's {@code BiomeGenBase.biomeList}: each of 1.2.5's biomes at its number, as they put themselves there as
     * they are built, and each a 1.2.5 mod builds. A biome both versions have is Beta's, a 1.2.5-only one the biome
     * Beta's worlds never hold ({@link #absent}), each with its 1.2.5 climate. A biome only Beta has is not there, as
     * 1.2.5 has no such biome and Beta keeps its climate per place. Forestry sorts its bees' climates by this list.
     */
    public static synchronized Biome[] list() {
        if (list == null) {
            list = new Biome[256];
            for (String entry : ABSENT.split(" ")) {
                absent(entry.substring(0, 1));
            }
            for (Map.Entry<Biome, Integer> biome : IDS.entrySet()) {
                if (biome.getValue() >= 0 && biome.getValue() <= LAST_125 || MODDED.contains(biome.getKey())) {
                    list[biome.getValue()] = biome.getKey();
                }
            }
        }
        return list;
    }

    /** 1.2.5's last biome number (jungle hills). */
    private static final int LAST_125 = 22;

    /** The biomes 1.2.5 mods build. */
    private static final java.util.Set<Biome> MODDED = java.util.Collections.newSetFromMap(new IdentityHashMap<>());

    private static int taken = -1;

    /** 1.2.5's {@code BiomeGenBase(id)}: the number, kept for the biome Beta's {@code Biome()} builds next. */
    public static synchronized void taking(int id) {
        taken = id;
    }

    public static synchronized void numbered(Object biome) {
        IDS.put((Biome) biome, taken);
        MODDED.add((Biome) biome);
        if (list != null && taken >= 0 && taken < 256) { // a mod's biome built after the list was read
            list[taken] = (Biome) biome;
        }
        taken = -1;
    }

    /** 1.2.5's {@code Chunk.getBiomeGenForWorldCoords(x, z, source)}: the biome of the chunk's column x, z. */
    public static Biome inChunk(WorldChunk chunk, int x, int z, BiomeSource source) {
        return source.getBiomes(chunk.chunkX * 16 + x, chunk.chunkZ * 16 + z, 1, 1)[0];
    }

    /** Each 1.2.5 biome's temperature ({@code 2 * id}) and rainfall, read out of the player's 1.2.5 JAR. */
    private static float[] climates = new float[0];

    public static void climates(float[] table) {
        climates = table;
    }

    /**
     * 1.2.5's {@code BiomeGenBase.temperature} and {@code rainfall}: a biome 1.2.5 also has answers 1.2.5's own,
     * which 1.2.5 keeps per biome (a forest is 0.7 and 0.8 wherever it stands); Beta keeps them per place, so a
     * biome only Beta has answers the place it was looked up at ({@code getBiomeGenForCoords}, as foliage colours),
     * and one read with no place stops the game, naming it.
     */
    public static float temperature(Biome biome) {
        float own = own(biome, 0);
        return Float.isNaN(own) ? (float) place(biome, "temperature")[0] : own;
    }

    public static float downfall(Biome biome) {
        float own = own(biome, 1);
        return Float.isNaN(own) ? (float) place(biome, "downfall")[1] : own;
    }

    private static synchronized float own(Biome biome, int which) {
        Integer id = IDS.get(biome);
        return id == null || id > 22 || 2 * id + which >= climates.length ? Float.NaN : climates[2 * id + which];
    }

    private static double[] place(Biome biome, String what) {
        double[] place = Worlds.placeOf(biome);
        if (place == null) {
            Vanilla.stop("the " + what + " of the biome " + id(biome) + " read with no place: Beta 1.7.3 keeps it per"
                    + " place");
        }
        return place;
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

    /**
     * ModLoader 1.2.5's {@code addSpawn(type, weight, least, most, category)}: the mob spawns by that weight in each of
     * Beta's overworld biomes, in place of an entry it had. Beta's spawner picks its own pack sizes, so the least and
     * most a pack holds are not kept.
     */
    @SuppressWarnings("unchecked")
    public static void addSpawn(Class<?> type, int weight, int least, int most, net.minecraft.entity.mob.MobCategory group) {
        Biome[] overworld = {Biome.RAINFOREST, Biome.SWAMPLAND, Biome.SEASONAL_FOREST, Biome.FOREST, Biome.SAVANNA,
            Biome.SHRUBLAND, Biome.TAIGA, Biome.DESERT, Biome.PLAINS, Biome.ICE_DESERT, Biome.TUNDRA};
        for (Biome biome : overworld) {
            java.util.List<net.minecraft.world.biome.Biome__SpawnEntry> entries = biome.getSpawnEntries(group);
            if (entries == null) {
                continue;
            }
            entries.removeIf(entry -> entry.type == type);
            entries.add(new net.minecraft.world.biome.Biome__SpawnEntry(type, weight));
        }
    }
}
