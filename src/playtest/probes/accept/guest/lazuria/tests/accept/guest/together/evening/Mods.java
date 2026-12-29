package lazuria.tests.accept.guest.together.evening;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/** What a mod's own objects keep and do, by its names, which are not there to compile against. */
final class Mods {
    private Mods() {
    }

    static Class<?> type(String name) {
        for (String full : new String[] {name, "net.minecraft.src." + name}) {
            try {
                return Class.forName(full);
            } catch (ClassNotFoundException none) {
                // not under this name
            }
        }
        throw new IllegalStateException("the pack has no " + name);
    }

    static boolean there(String name) {
        try {
            Class.forName(name, false, Mods.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException | LinkageError none) {
            return false;
        }
    }

    /** A field of the object, or a static one of the class. */
    static Object get(Object of, String field) {
        try {
            return field(of, field).get(of instanceof Class ? null : of);
        } catch (IllegalAccessException closed) {
            throw new IllegalStateException(closed);
        }
    }

    static void set(Object of, String field, Object value) {
        try {
            field(of, field).set(of instanceof Class ? null : of, value);
        } catch (IllegalAccessException closed) {
            throw new IllegalStateException(closed);
        }
    }

    private static Field field(Object of, String field) {
        for (Class<?> type = of instanceof Class ? (Class<?>) of : of.getClass(); type != null; type = type.getSuperclass()) {
            for (Field each : type.getDeclaredFields()) {
                if (each.getName().equals(field)) {
                    each.setAccessible(true);
                    return each;
                }
            }
        }
        throw new IllegalStateException(of + " has no " + field);
    }

    /** Its method of that name with so many parameters. */
    static Object call(Object of, String method, Object... with) {
        for (Class<?> type = of.getClass(); type != null; type = type.getSuperclass()) {
            for (Method each : type.getDeclaredMethods()) {
                if (each.getName().equals(method) && each.getParameterTypes().length == with.length) {
                    try {
                        each.setAccessible(true);
                        return each.invoke(of, with);
                    } catch (ReflectiveOperationException error) {
                        throw new IllegalStateException(error);
                    }
                }
            }
        }
        throw new IllegalStateException(of + " has no " + method);
    }
}
