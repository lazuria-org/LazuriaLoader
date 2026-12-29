package lazuria.tests.accept.guest.together;

import java.lang.reflect.Array;
import java.lang.reflect.Field;

/** What a mod's class keeps in a static field, and in the fields of what that holds: {@code kept TYPE FIELD...}. */
final class Kept {
    private Kept() {
    }

    static String of(String[] f) {
        try {
            Object held = field(type(f[1]), f[2]).get(null);
            return held == null ? "null" : in(held, f, 3);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
    }

    /** The same from a thing at hand on, its fields named from {@code from}. */
    static String in(Object held, String[] f, int from) {
        try {
            for (int i = from; i < f.length; i++) {
                if (held.getClass().isArray()) {
                    held = Array.get(held, Integer.parseInt(f[i]));
                    continue;
                }
                held = field(held.getClass(), f[i]).get(held);
                if (held == null) {
                    return "null";
                }
            }
            return String.valueOf(held);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
    }

    static Class<?> type(String name) throws ClassNotFoundException {
        try {
            return Class.forName(name, true, Kept.class.getClassLoader());
        } catch (ClassNotFoundException moved) {
            return Class.forName("era125." + name, true, Kept.class.getClassLoader());
        }
    }

    private static Field field(Class<?> type, String name) throws NoSuchFieldException {
        for (Class<?> at = type; at != null; at = at.getSuperclass()) {
            for (Field field : at.getDeclaredFields()) {
                if (field.getName().equals(name)) {
                    field.setAccessible(true);
                    return field;
                }
            }
        }
        throw new NoSuchFieldException(type.getName() + "." + name);
    }
}
