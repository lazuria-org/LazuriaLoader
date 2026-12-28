package lazuria.mods.bridge125.api.era;

import java.util.Map;
import java.util.Random;
import java.util.WeakHashMap;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.MobEntity;

/**
 * 1.2.5's mob state the AI reads and writes, which Beta's mobs keep none of: the attack target, the attacker
 * (revenge target) and the last mob attacked, the head's yaw, the speed the AI moves at, the experience dropped, and
 * a village house. Kept per mob by the bridge while the game runs. Beta's mobs have no house, so a mob may go
 * anywhere; the forward speed, jumping and random are Beta's own fields.
 */
public final class MobTargets {
    /** A mob's 1.2.5 state. */
    private static final class State {
        MobEntity target;
        MobEntity attacker;
        MobEntity attacked;
        float headYaw;
        float lastHeadYaw;
        float speed;
        int xp;
    }

    private static final Map<MobEntity, State> STATES = new WeakHashMap<>();

    private MobTargets() {
    }

    private static synchronized State of(MobEntity mob) {
        return STATES.computeIfAbsent(mob, m -> new State());
    }

    public static MobEntity getAttackTarget(MobEntity mob) {
        return of(mob).target;
    }

    public static void setAttackTarget(MobEntity mob, MobEntity target) {
        of(mob).target = target;
    }

    public static MobEntity attackTarget(MobEntity mob) {
        return getAttackTarget(mob);
    }

    public static void attackTarget(MobEntity mob, MobEntity target) {
        setAttackTarget(mob, target);
    }

    public static MobEntity getAttacker(MobEntity mob) {
        return of(mob).attacker;
    }

    private static final Overrides SET_ATTACKER = new Overrides("m_00266645", MobEntity.class);
    private static final Overrides EAT_GRASS = new Overrides("m_58350462");

    /** 1.2.5's {@code setRevengeTarget(attacker)}: the mob's override, else kept. */
    public static void setAttacker(MobEntity mob, MobEntity attacker) {
        java.lang.reflect.Method own = SET_ATTACKER.of(mob);
        if (own != null) {
            Overrides.call(own, mob, attacker);
        } else {
            setAttackerSuper(mob, attacker);
        }
    }

    public static void setAttackerSuper(MobEntity mob, MobEntity attacker) {
        of(mob).attacker = attacker;
    }

    public static MobEntity attacker(MobEntity mob) {
        return getAttacker(mob);
    }

    public static void attacker(MobEntity mob, MobEntity attacker) {
        of(mob).attacker = attacker;
    }

    public static MobEntity getLastAttackedMob(MobEntity mob) {
        return of(mob).attacked;
    }

    /** As 1.2.5's: only a mob is kept. */
    public static void setLastAttackedMob(MobEntity mob, Entity attacked) {
        if (attacked instanceof MobEntity) {
            of(mob).attacked = (MobEntity) attacked;
        }
    }

    public static float headYaw(MobEntity mob) {
        return of(mob).headYaw;
    }

    public static void headYaw(MobEntity mob, float yaw) {
        State s = of(mob);
        s.lastHeadYaw = s.headYaw;
        s.headYaw = yaw;
    }

    public static float lastHeadYaw(MobEntity mob) {
        return of(mob).lastHeadYaw;
    }

    public static void lastHeadYaw(MobEntity mob, float yaw) {
        of(mob).lastHeadYaw = yaw;
    }

    /** 1.2.5's {@code getAIMoveSpeed()} and {@code setAIMoveSpeed}: the speed the movement control moves the mob at. */
    public static float getSpeed(MobEntity mob) {
        return of(mob).speed;
    }

    /** {@code setAIMoveSpeed(speed)}: kept, and the mob walks forward at it, as 1.2.5's moves it on. */
    public static void setSpeed(MobEntity mob, float speed) {
        of(mob).speed = speed;
        mob.forwardSpeed = speed;
    }

    public static void setForwardSpeed(MobEntity mob, float speed) {
        mob.forwardSpeed = speed;
    }

    public static void setJumping(MobEntity mob, boolean jumping) {
        mob.jumping = jumping;
    }

    public static Random getRandom(MobEntity mob) {
        return mob.random;
    }

    public static int xpDrop(MobEntity mob) {
        return of(mob).xp;
    }

    public static void xpDrop(MobEntity mob, int xp) {
        of(mob).xp = xp;
    }

    /** Beta's mobs have no house: any place is within reach, there is none to keep or forget. */
    public static boolean canReachHouse(MobEntity mob) {
        return true;
    }

    public static boolean canReachHouse(MobEntity mob, int x, int y, int z) {
        return true;
    }

    public static boolean hasHouse(MobEntity mob) {
        return false;
    }

    public static float getMaxHouseDistance(MobEntity mob) {
        return -1.0F;
    }

    public static void setVillagerHousePos(MobEntity mob, int x, int y, int z, int distance) {
        // Beta has no villages
    }

    public static void removeHouse(MobEntity mob) {
        // Beta has no villages
    }

    /** 1.2.5's {@code eatGrassBonus()}: the mob's override, else nothing. */
    public static void eatGrass(MobEntity mob) {
        java.lang.reflect.Method own = EAT_GRASS.of(mob);
        if (own != null) {
            Overrides.call(own, mob);
        }
    }

    public static void eatGrassSuper(MobEntity mob) {
    }

    public static int stuckArrows(MobEntity mob) {
        return 0;
    }

    public static void stuckArrows(MobEntity mob, int arrows) {
        // Beta draws no arrows stuck in a mob
    }

    /** 1.2.5's {@code EntityLiving.getAge()}: the ticks the mob has gone without a player near, Beta's despawn count. */
    public static int age(MobEntity mob) {
        return mob.farFromPlayerTicks;
    }

    /** 1.2.5's {@code EntityLiving.canAttackClass}: any kind but creepers and ghasts, as 1.2.5 answers. */
    public static boolean canAttackClass(MobEntity mob, Class<?> kind) {
        return kind != net.minecraft.entity.mob.monster.CreeperEntity.class
                && kind != net.minecraft.entity.mob.monster.GhastEntity.class;
    }
}
