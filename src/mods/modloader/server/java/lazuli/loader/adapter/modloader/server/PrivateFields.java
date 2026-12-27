package lazuli.loader.adapter.modloader.server;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import lazuli.loader.spi.Mappings;

/**
 * ModLoader's private field access. A field named in official names is looked up under its runtime
 * name; a final field is written through {@code Unsafe}, as ModLoader's cleared-modifier write did
 * on Java 8.
 */
public final class PrivateFields {
    private static final Object UNSAFE = unsafe();

    private PrivateFields() {
    }

    public static Field byName(Mappings mappings, Class<?> owner, String name) throws NoSuchFieldException {
        String runtimeOwner = owner.getName().replace('.', '/');
        String official = mappings.unmapClass("official", runtimeOwner);
        String runtimeName = official.equals(runtimeOwner) && !runtimeOwner.startsWith("net/minecraft/") ? name
                : mappings.mapField("official", official, name, null);
        Field field = owner.getDeclaredField(runtimeName);
        field.setAccessible(true);
        return field;
    }

    public static Field byIndex(Class<?> owner, int index) {
        Field field = owner.getDeclaredFields()[index];
        field.setAccessible(true);
        return field;
    }

    public static Object get(Field field, Object target) {
        try {
            return field.get(target);
        } catch (IllegalAccessException error) {
            throw new IllegalStateException(error);
        }
    }

    public static void set(Field field, Object target, Object value) {
        try {
            if (!Modifier.isFinal(field.getModifiers())) {
                field.set(target, value);
                return;
            }
            boolean isStatic = Modifier.isStatic(field.getModifiers());
            Object base = isStatic ? call("staticFieldBase", field) : target;
            long offset = (Long) call(isStatic ? "staticFieldOffset" : "objectFieldOffset", field);
            Class<?> type = field.getType();
            if (type.isPrimitive() && type != int.class && type != boolean.class && type != float.class
                    && type != double.class && type != long.class) {
                throw new IllegalArgumentException("final " + type + " fields are not writable: " + field);
            }
            String kind = type.isPrimitive() ? Character.toUpperCase(type.getName().charAt(0))
                    + type.getName().substring(1) : "Object";
            Class<?> parameter = type.isPrimitive() ? type : Object.class;
            UNSAFE.getClass().getMethod("put" + kind + "Volatile", Object.class, long.class, parameter)
                    .invoke(UNSAFE, base, offset, value);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("cannot write " + field, error);
        }
    }

    private static Object call(String method, Field field) throws ReflectiveOperationException {
        return UNSAFE.getClass().getMethod(method, Field.class).invoke(UNSAFE, field);
    }

    private static Object unsafe() {
        try {
            Field field = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe");
            field.setAccessible(true);
            return field.get(null);
        } catch (ReflectiveOperationException error) {
            throw new ExceptionInInitializerError(error);
        }
    }
}
