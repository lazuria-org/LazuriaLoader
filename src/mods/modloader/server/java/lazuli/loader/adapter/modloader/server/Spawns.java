package lazuli.loader.adapter.modloader.server;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.entity.mob.MobCategory;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.biome.Biome__SpawnEntry;
import net.minecraft.world.biome.HellBiome;

/** ModLoader's spawn list edits over the standard biomes (every static Biome field but Hell). */
public final class Spawns {
    private static Biome[] standard;

    private Spawns() {
    }

    public static synchronized Biome[] standardBiomes() {
        if (standard == null) {
            List<Biome> biomes = new ArrayList<>();
            for (Field field : Biome.class.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers()) && field.getType().isAssignableFrom(Biome.class)) {
                    Biome biome = (Biome) PrivateFields.get(field, null);
                    if (!(biome instanceof HellBiome)) {
                        biomes.add(biome);
                    }
                }
            }
            standard = biomes.toArray(new Biome[0]);
        }
        return standard;
    }

    /** A mob class by its entity name, or {@code null} when the name is unknown or not a mob. */
    public static Class<?> mob(String name) {
        Map<?, ?> byName = (Map<?, ?>) PrivateFields.get(PrivateFields.byIndex(net.minecraft.entity.Entities.class, 0),
                null);
        Class<?> type = (Class<?>) byName.get(name);
        return type != null && MobEntity.class.isAssignableFrom(type) ? type : null;
    }

    /** {@link #add} for a mob named by its entity name; an unknown name is ignored. */
    public static void add(String name, int weight, MobCategory category, Biome[] biomes) {
        Class<?> type = mob(name);
        if (type != null) {
            add(type, weight, category, biomes);
        }
    }

    /** {@link #remove} for a mob named by its entity name; an unknown name is ignored. */
    public static void remove(String name, MobCategory category, Biome[] biomes) {
        Class<?> type = mob(name);
        if (type != null) {
            remove(type, category, biomes);
        }
    }

    @SuppressWarnings("unchecked")
    public static void add(Class<?> type, int weight, MobCategory category, Biome[] biomes) {
        if (type == null) {
            throw new IllegalArgumentException("entityClass cannot be null");
        }
        if (category == null) {
            throw new IllegalArgumentException("spawnList cannot be null");
        }
        for (Biome biome : biomes == null ? standardBiomes() : biomes) {
            List<Object> entries = biome.getSpawnEntries(category);
            if (entries == null) {
                continue;
            }
            boolean found = false;
            for (Object entry : entries) {
                Biome__SpawnEntry spawn = (Biome__SpawnEntry) entry;
                if (spawn.type == type) {
                    spawn.weight = weight;
                    found = true;
                    break;
                }
            }
            if (!found) {
                entries.add(new Biome__SpawnEntry(type, weight));
            }
        }
    }

    public static void remove(Class<?> type, MobCategory category, Biome[] biomes) {
        if (type == null) {
            throw new IllegalArgumentException("entityClass cannot be null");
        }
        if (category == null) {
            throw new IllegalArgumentException("spawnList cannot be null");
        }
        for (Biome biome : biomes == null ? standardBiomes() : biomes) {
            List<?> entries = biome.getSpawnEntries(category);
            if (entries == null) {
                continue;
            }
            for (Object entry : entries) {
                if (((Biome__SpawnEntry) entry).type == type) {
                    entries.remove(entry);
                    break;
                }
            }
        }
    }
}
