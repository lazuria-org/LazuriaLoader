package lazuli.loader.adapter.bridge125.api.era;

import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.projectile.ArrowEntity;

/**
 * 1.2.5's arrow members Beta's arrow lacks: an arrow shot by any entity, its damage, its knockback ({@code punch})
 * and whether it is a critical hit. Each is kept per arrow, starting as 1.2.5 starts it; Beta's own arrow hits for
 * its fixed damage, so they matter to a mod arrow that reads them back.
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
}
