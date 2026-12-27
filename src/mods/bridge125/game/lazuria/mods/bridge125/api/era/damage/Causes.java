package lazuria.mods.bridge125.api.era.damage;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import lazuria.mods.bridge125.api.era.Mobs;
import lazuria.mods.bridge125.api.era.Vanilla;
import net.minecraft.entity.Entity;

/**
 * The 1.2.5 {@code DamageSource} of the hits Beta's own code gives ({@code DamageSites}): Beta tells the entity only
 * who hit it, so a 1.2.5 armor that takes falls (IC2's quantum boots) or a mob that fire does not hurt could not tell
 * one cause from another. The cause is named for the time of the hit; without the translated class no mod asks for it.
 */
public final class Causes {
    /** The 1.2.5 damage source of the hit under way, when one is named (here, or by a mod: {@code Mobs.takeDamage}). */
    public static final ThreadLocal<Object> SOURCE = new ThreadLocal<>();

    private static final String TYPE = "C_83334639";
    private static final Object NONE = new Object();
    private static final Map<String, Object> KNOWN = new ConcurrentHashMap<>();

    private Causes() {
    }

    /** A hit by the constant cause of that 1.2.5 field ({@code DamageSource.FALL}). */
    public static boolean hit(Entity hurt, Entity attacker, int amount, String field) {
        return named(KNOWN.computeIfAbsent(field, f -> {
            Class<?> type = type();
            try {
                return type == null ? NONE : type.getField(f).get(null);
            } catch (ReflectiveOperationException error) {
                throw new IllegalStateException("1.2.5 bridge: DamageSource." + f, error);
            }
        }), hurt, attacker, amount);
    }

    /** A hit by a missile, whose 1.2.5 cause the static method makes of it and of who shot it (itself for none). */
    public static boolean shot(Entity hurt, Entity attacker, int amount, Entity missile, String maker) {
        Object method = KNOWN.computeIfAbsent(maker, m -> {
            Class<?> type = type();
            for (Method own : type == null ? new Method[0] : type.getMethods()) {
                if (own.getName().equals(m)) {
                    return own;
                }
            }
            return NONE;
        });
        try {
            return named(method == NONE ? NONE : ((Method) method).invoke(null, missile, attacker == null ? missile
                    : attacker), hurt, attacker, amount);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("1.2.5 bridge: DamageSource." + maker, error);
        }
    }

    /** A mob's or a player's own strike. */
    public static boolean struck(Entity hurt, Entity attacker, int amount, String unused) {
        return named(attacker == null || type() == null ? NONE : Mobs.source(attacker), hurt, attacker, amount);
    }

    private static boolean named(Object source, Entity hurt, Entity attacker, int amount) {
        Object before = SOURCE.get();
        if (source == NONE || before != null) { // a 1.2.5 mod's own call named it already
            return hurt.takeDamage(attacker, amount);
        }
        SOURCE.set(source);
        try {
            return hurt.takeDamage(attacker, amount);
        } finally {
            SOURCE.remove();
        }
    }

    private static Class<?> type() {
        Object type = KNOWN.computeIfAbsent(TYPE, t -> {
            try {
                return Vanilla.type(t);
            } catch (IllegalStateException absent) { // no installed mod reaches it, so none was translated
                return NONE;
            }
        });
        return type == NONE ? null : (Class<?>) type;
    }
}
