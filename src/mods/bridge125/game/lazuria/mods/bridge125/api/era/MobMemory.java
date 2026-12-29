package lazuria.mods.bridge125.api.era;

import java.lang.reflect.Field;
import net.minecraft.entity.mob.MobEntity;

/**
 * A mob's controls refer back to their owner, and two mobs can target each other. A static table would keep
 * both even with weak keys. The transient field added by MobSites lets the mob own the whole cycle.
 */
final class MobMemory {
    private static Field mind;
    Object goals;
    Object targetGoals;
    Object navigation;
    Object look;
    Object movement;
    Object jump;
    Object visibility;
    Object body;
    MobEntity target;
    MobEntity attacker;
    MobEntity attacked;
    float headYaw;
    float lastHeadYaw;
    float speed;
    int xp;

    private MobMemory() {
    }

    static synchronized MobMemory of(MobEntity mob) {
        try {
            if (mind == null) {
                mind = MobEntity.class.getField("lazuria$mind");
            }
            MobMemory state = (MobMemory) mind.get(mob);
            if (state == null) {
                state = new MobMemory();
                mind.set(mob, state);
            }
            return state;
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("1.2.5 bridge: the mob's AI state", error);
        }
    }
}
