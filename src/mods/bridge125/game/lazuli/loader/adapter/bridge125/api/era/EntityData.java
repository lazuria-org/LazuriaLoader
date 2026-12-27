package lazuli.loader.adapter.bridge125.api.era;

import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.entity.Entity;
import net.minecraft.nbt.NbtCompound;

/**
 * Forge 1.2.5's {@code Entity.getEntityData()}: a compound a mod keeps on any entity (Railcraft's cart
 * links), saved with the entity as {@code ForgeData} and read back with it. Beta's entity saving calls
 * {@link #written} and {@link #read} while 1.2.5 mods are installed ({@code forge-entity-data}), and a
 * player's 1.2.5 experience with it ({@link Experience}), a mob's 1.2.5 status effects ({@link MobEffects}), and a
 * 1.2.5 mod animal's age and love; an entity no mod gave data saves as before.
 */
public final class EntityData {
    private static final String KEY = "ForgeData";
    private static final Map<Entity, NbtCompound> DATA = new WeakHashMap<>();

    private EntityData() {
    }

    public static synchronized NbtCompound getEntityData(Entity entity) {
        return DATA.computeIfAbsent(entity, e -> new NbtCompound());
    }

    /** Beta wrote the entity's compound: its Forge data goes in beside, when a mod gave it some. */
    public static synchronized void written(Entity entity, NbtCompound nbt) {
        NbtCompound data = DATA.get(entity);
        if (data != null && !data.getValues().isEmpty()) {
            nbt.putCompound(KEY, data);
        }
        if (entity instanceof net.minecraft.entity.mob.player.PlayerEntity) {
            Experience.written((net.minecraft.entity.mob.player.PlayerEntity) entity, nbt);
        }
        if (entity instanceof net.minecraft.entity.mob.MobEntity) {
            MobEffects.written((net.minecraft.entity.mob.MobEntity) entity, nbt);
        }
        if (entity instanceof net.minecraft.entity.mob.animal.AnimalEntity
                && CodeSources.translated(entity.getClass())) {
            // a 1.2.5 mod's animal saves as 1.2.5's EntityAnimal does: its growing age and its love, 0 on Beta,
            // where an animal is grown and never in love (Mobs.growingAge)
            for (String key : new String[] {"Age", "InLove"}) {
                if (!nbt.contains(key)) {
                    nbt.putInt(key, 0);
                }
            }
        }
    }

    /** Beta read the entity's compound: its Forge data comes back with it. */
    public static synchronized void read(Entity entity, NbtCompound nbt) {
        if (nbt.contains(KEY)) {
            DATA.put(entity, nbt.getCompound(KEY));
        }
        if (entity instanceof net.minecraft.entity.mob.player.PlayerEntity) {
            Experience.read((net.minecraft.entity.mob.player.PlayerEntity) entity, nbt);
        }
        if (entity instanceof net.minecraft.entity.mob.MobEntity) {
            MobEffects.read((net.minecraft.entity.mob.MobEntity) entity, nbt);
        }
    }

    private static java.lang.reflect.Field entries;

    /** 1.2.5's {@code DataWatcher.getWatchableObjectShort(id)}: Beta's synced data keeps shorts and reads none back. */
    public static synchronized short getShort(net.minecraft.entity.data.SyncedData data, int id) {
        try {
            if (entries == null) {
                for (java.lang.reflect.Field field : data.getClass().getDeclaredFields()) {
                    if (Map.class.isAssignableFrom(field.getType())
                            && !java.lang.reflect.Modifier.isStatic(field.getModifiers())) {
                        field.setAccessible(true);
                        entries = field;
                    }
                }
            }
            Object entry = ((Map<?, ?>) entries.get(data)).get(id);
            return ((Number) ((net.minecraft.entity.data.SyncedData__Entry) entry).getValue()).shortValue();
        } catch (IllegalAccessException error) {
            throw new IllegalStateException("1.2.5 bridge: synced data " + id, error);
        }
    }

    private static final Overrides SIT = new Overrides("shouldRiderSit");

    /**
     * Forge's {@code Entity.isRiding()}, as Beta's patched one answers it ({@code EntitySites}): riding, and the
     * vehicle's {@code shouldRiderSit()} (an override, else true) lets the rider sit.
     */
    public static boolean sits(boolean riding, Entity entity) {
        Entity vehicle = entity.vehicle;
        if (!riding || vehicle == null) {
            return riding;
        }
        java.lang.reflect.Method own = SIT.of(vehicle);
        return own == null || (Boolean) Overrides.call(own, vehicle);
    }
}
