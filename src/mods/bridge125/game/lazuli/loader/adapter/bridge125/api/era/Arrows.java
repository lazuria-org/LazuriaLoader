package lazuli.loader.adapter.bridge125.api.era;

import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.projectile.ArrowEntity;

/**
 * 1.2.5's arrow members Beta's arrow lacks: an arrow shot by any entity, its damage, its knockback ({@code punch})
 * and whether it is a critical hit. Each is kept per arrow, starting as 1.2.5 starts it; Beta's own arrow hits for
 * its fixed damage, so they matter to a mod arrow that reads them back. And 1.2.5's shot at a target ({@link #aimed}).
 */
public final class Arrows {
    /** {damage, punch, critical (0 or 1)}, and the shooter when it is not a mob. */
    private static final Map<ArrowEntity, double[]> KEPT = new WeakHashMap<>();
    private static final Map<ArrowEntity, Entity> SHOOTERS = new WeakHashMap<>();

    private Arrows() {
    }

    private static double[] of(ArrowEntity arrow) {
        return KEPT.computeIfAbsent(arrow, a -> new double[] {2.0, 0.0, 0.0});
    }

    /** 1.2.5's {@code shootingEntity}: Beta's shooter, a mob, else the other entity kept for the arrow. */
    public static synchronized Entity shooter(ArrowEntity arrow) {
        return arrow.shooter != null ? arrow.shooter : SHOOTERS.get(arrow);
    }

    public static synchronized void shooter(ArrowEntity arrow, Entity shooter) {
        arrow.shooter = shooter instanceof MobEntity ? (MobEntity) shooter : null;
        if (shooter instanceof MobEntity || shooter == null) {
            SHOOTERS.remove(arrow);
        } else {
            SHOOTERS.put(arrow, shooter);
        }
    }

    public static synchronized double getDamage(ArrowEntity arrow) {
        return of(arrow)[0];
    }

    public static synchronized void setDamage(ArrowEntity arrow, double damage) {
        of(arrow)[0] = damage;
    }

    public static synchronized void setPunchLevel(ArrowEntity arrow, int level) {
        of(arrow)[1] = level;
    }

    /** 1.2.5's {@code arrowCritical}. */
    public static synchronized boolean critical(ArrowEntity arrow) {
        return of(arrow)[2] != 0.0;
    }

    public static synchronized void critical(ArrowEntity arrow, boolean critical) {
        of(arrow)[2] = critical ? 1.0 : 0.0;
    }

    /** The target, speed and spread of a 1.2.5 arrow shot at a mob, for the arrow Beta's constructor builds next. */
    private static Object[] aim;

    public static synchronized void aimTaking(MobEntity target, float speed, float spread) {
        aim = new Object[] {target, speed, spread};
    }

    /**
     * 1.2.5's {@code EntityArrow(world, shooter, target, speed, spread)} after Beta's {@code (world, shooter)}: the
     * arrow leaves a block from the shooter's eyes toward the target's, aimed a fifth of the distance high.
     */
    public static synchronized void aimed(Object built) {
        Object[] taken = aim;
        aim = null;
        if (taken == null || !(built instanceof ArrowEntity) || ((ArrowEntity) built).shooter == null) {
            return;
        }
        ArrowEntity arrow = (ArrowEntity) built;
        MobEntity shooter = arrow.shooter;
        MobEntity target = (MobEntity) taken[0];
        double y = shooter.y + shooter.getEyeHeight() - 0.1;
        double dx = target.x - shooter.x;
        double dy = target.y + target.getEyeHeight() - 0.7 - y;
        double dz = target.z - shooter.z;
        double flat = Math.sqrt(dx * dx + dz * dz);
        if (flat < 1.0E-7) {
            return;
        }
        float yaw = (float) (Math.atan2(dz, dx) * 180.0 / Math.PI) - 90.0F;
        float pitch = (float) -(Math.atan2(dy, flat) * 180.0 / Math.PI);
        arrow.setPositionAndAngles(shooter.x + dx / flat, y, shooter.z + dz / flat, yaw, pitch);
        arrow.eyeHeight = 0.0F;
        arrow.shoot(dx, dy + (float) flat * 0.2F, dz, (Float) taken[1], (Float) taken[2]);
    }
}
