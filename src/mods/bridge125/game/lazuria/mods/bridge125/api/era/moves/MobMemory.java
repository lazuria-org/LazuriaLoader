package lazuria.mods.bridge125.api.era.moves;

import java.lang.reflect.Field;
import net.minecraft.entity.mob.MobEntity;

/**
 * A mob's controls refer back to their owner, and two mobs can target each other. A static table would keep
 * both even with weak keys. The transient field added by MobSites lets the mob own the whole cycle.
 */
public final class MobMemory {
    private static Field mind;
    public boolean started;
    public Object goals;
    public Object targetGoals;
    public Object navigation;
    public Object look;
    public Object movement;
    public Object jump;
    public Object visibility;
    public Object body;
    public MobEntity target;
    public MobEntity attacker;
    public MobEntity attacked;
    public float headYaw;
    public float lastHeadYaw;
    public float speed;
    public int xp;

    private MobMemory() {
    }

    /** Beta asks every mob every tick. Only a mob that ran the starter needs memory for this answer. */
    public static synchronized boolean started(MobEntity mob) {
        MobMemory state = mind == null ? null : read(mob, false);
        return state != null && state.started;
    }

    public static synchronized MobMemory of(MobEntity mob) {
        return read(mob, true);
    }

    private static MobMemory read(MobEntity mob, boolean create) {
        try {
            if (mind == null) {
                mind = MobEntity.class.getField("lazuria$mind");
            }
            MobMemory state = (MobMemory) mind.get(mob);
            if (state == null && create) {
                state = new MobMemory();
                mind.set(mob, state);
            }
            return state;
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("1.2.5 bridge: the mob's AI state", error);
        }
    }
}
