package lazuria.multiplayer.modcode;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * A mod object's save code that the host runs for its own sync, where single player would not run it then
 * (rule {@code entities.save-unchanged}): what the save changes in the object's own fields is put back, so
 * the host's extra call leaves the game as single player has it. Thaumcraft's singularity reads its fuse
 * from the tag it writes (its read and write are swapped): the host's spawn data for a guest reset the fuse
 * to 0 and it burst at its thrower.
 */
public final class UnchangedSave {
    private static final ClassValue<Field[]> FIELDS = new ClassValue<Field[]>() {
        @Override
        protected Field[] computeValue(Class<?> type) {
            List<Field> out = new ArrayList<>();
            for (Field f : type.getDeclaredFields()) {
                int m = f.getModifiers();
                if (Modifier.isStatic(m) || Modifier.isFinal(m)) {
                    continue;
                }
                try {
                    f.setAccessible(true);
                    out.add(f);
                } catch (RuntimeException closed) {
                    // a field the module system keeps closed: not a mod's
                }
            }
            return out.toArray(new Field[0]);
        }
    };

    private UnchangedSave() {
    }

    /** {@code save}'s result; the fields of {@code object}'s classes that {@code own} accepts are as before it. */
    public static <T> T call(Object object, Predicate<Class<?>> own, Supplier<T> save) {
        List<Field> fields = new ArrayList<>();
        for (Class<?> c = object.getClass(); c != null && own.test(c); c = c.getSuperclass()) {
            for (Field f : FIELDS.get(c)) {
                fields.add(f);
            }
        }
        Object[] before = new Object[fields.size()];
        for (int i = 0; i < before.length; i++) {
            before[i] = get(fields.get(i), object);
        }
        try {
            return save.get();
        } finally {
            for (int i = 0; i < before.length; i++) {
                Field f = fields.get(i);
                Object now = get(f, object);
                if (now != before[i] && (now == null || !f.getType().isPrimitive() || !now.equals(before[i]))) {
                    set(f, object, before[i]);
                }
            }
        }
    }

    private static Object get(Field f, Object object) {
        try {
            return f.get(object);
        } catch (IllegalAccessException error) {
            throw new IllegalStateException("cannot read " + f, error);
        }
    }

    private static void set(Field f, Object object, Object value) {
        try {
            f.set(object, value);
        } catch (IllegalAccessException error) {
            throw new IllegalStateException("cannot put back " + f, error);
        }
    }
}
