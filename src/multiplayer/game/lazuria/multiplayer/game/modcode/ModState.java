package lazuria.multiplayer.game.modcode;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A mod's own state, as a replay keeps it per player ({@link GuestReplay}): the fields it reads and
 * writes for "the local player", taken and put back as a whole.
 */
final class ModState {
    private static final Map<Class<?>, Field[]> FIELDS = new HashMap<>();

    private ModState() {
    }

    /**
     * The mod's own fields: non-final ones of its classes below the loader's base class, static ones of
     * its own class and of the other mod classes whose static fields its hook writes.
     */
    static synchronized Field[] fields(Class<?> type) {
        Field[] cached = FIELDS.get(type);
        if (cached != null) {
            return cached;
        }
        List<Field> out = new ArrayList<>();
        for (Class<?> c = type; c != null && c != Object.class && !c.getName().equals("BaseMod")
                && !c.getName().endsWith(".BaseMod"); c = c.getSuperclass()) {
            for (Field f : c.getDeclaredFields()) {
                int m = f.getModifiers();
                if (Modifier.isFinal(m) || (Modifier.isStatic(m) && c != type) || f.isSynthetic()) {
                    continue;
                }
                try {
                    f.setAccessible(true);
                    out.add(f);
                } catch (RuntimeException error) {
                    // a field the loader cannot reach stays shared
                }
            }
        }
        for (String name : lazuria.multiplayer.modcode.PlayerTicks.playerState(type)) {
            try {
                for (Field f : Class.forName(name, false, type.getClassLoader()).getDeclaredFields()) {
                    int m = f.getModifiers();
                    if (Modifier.isStatic(m) && !Modifier.isFinal(m) && !f.isSynthetic()) {
                        f.setAccessible(true);
                        out.add(f);
                    }
                }
            } catch (ClassNotFoundException | LinkageError | RuntimeException error) {
                // a class the loader cannot reach stays shared
            }
        }
        cached = out.toArray(new Field[0]);
        FIELDS.put(type, cached);
        return cached;
    }

    static Object[] read(Object mod, Field[] fields) {
        Object[] out = new Object[fields.length];
        for (int i = 0; i < fields.length; i++) {
            try {
                out[i] = fields[i].get(Modifier.isStatic(fields[i].getModifiers()) ? null : mod);
            } catch (IllegalAccessException error) {
                throw new IllegalStateException(error);
            }
        }
        return out;
    }

    static void write(Object mod, Field[] fields, Object[] values) {
        for (int i = 0; i < fields.length; i++) {
            try {
                fields[i].set(Modifier.isStatic(fields[i].getModifiers()) ? null : mod, values[i]);
            } catch (IllegalAccessException error) {
                throw new IllegalStateException(error);
            }
        }
    }

}
