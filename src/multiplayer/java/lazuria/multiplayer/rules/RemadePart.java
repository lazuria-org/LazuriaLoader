package lazuria.multiplayer.rules;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;

/** What a part of a mod's keeps of the part it was made in place of (rule {@code guest.block-entity-rebuilt}). */
public final class RemadePart {
    private RemadePart() {
    }

    /** What {@code old} held of the {@code kind} and {@code now}, made in its place, does not; in their parts too. */
    public static void keep(Object old, Object now, Class<?> kind, int depth) {
        if (old == null || now == null || old == now || old.getClass() != now.getClass() || depth == 0) {
            return;
        }
        for (Class<?> type = old.getClass(); type != null && type != Object.class; type = type.getSuperclass()) {
            for (Field field : type.getDeclaredFields()) {
                if (!reference(field)) {
                    continue;
                }
                Object had = value(field, old);
                Object has = value(field, now);
                if (kind.isAssignableFrom(field.getType())) {
                    if (has == null && had != null) {
                        give(field, now, had);
                    }
                } else if (had != null && has != null && had.getClass().getName().indexOf('.') >= 0
                        && !had.getClass().getName().startsWith("java")) {
                    keep(had, has, kind, depth - 1);
                }
            }
        }
    }

    /**
     * The fields among these that hold {@code old} hold {@code now} instead, which was made in its place (rule
     * {@code guest.block-entity-followed}).
     */
    public static void follow(Iterable<Field> fields, Object holder, Object old, Object now) {
        for (Field field : fields) {
            if (field.getType().isInstance(now) && value(field, holder) == old) {
                give(field, holder, now);
            }
        }
    }

    /** Whether the field holds one object of its holder's. */
    public static boolean reference(Field field) {
        return !field.getType().isPrimitive() && !field.getType().isArray() && !Modifier.isStatic(field.getModifiers());
    }

    /** The field's value, null where it cannot be read. */
    public static Object value(Field field, Object holder) {
        try {
            field.setAccessible(true);
            return field.get(holder);
        } catch (IllegalAccessException | RuntimeException unreadable) {
            return null;
        }
    }

    private static void give(Field field, Object holder, Object value) {
        try {
            field.set(holder, value);
        } catch (IllegalAccessException | RuntimeException refused) {
            // a field that cannot be set stays as the mod made it
        }
    }
}
