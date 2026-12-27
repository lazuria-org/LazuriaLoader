package lazuli.loader.core.mapping;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * {@code Field.modifiers} where the JDK no longer has it. Classic mods clear a field's {@code final}
 * flag through the private field {@code Field.modifiers} before they set it (ModLoader's
 * {@code setPrivateValue}, its armour list); from Java 12 on, reflection hides that field. A lookup
 * of it that fails gets a stand-in; clearing {@code final} through the stand-in unlocks the field, and
 * a later {@code Field.set} of an unlocked static final field writes it as the old JDK did. Where the
 * JDK still has the field (Java 8), nothing here is reached.
 */
final class FinalFields {
    @SuppressWarnings("unused") // the stand-in's own storage; reads and writes go to the target field
    private static int modifiers;
    static final Field STAND_IN;
    private static final Set<String> UNLOCKED = Collections.synchronizedSet(new HashSet<String>());

    static {
        try {
            STAND_IN = FinalFields.class.getDeclaredField("modifiers");
        } catch (NoSuchFieldException impossible) {
            throw new ExceptionInInitializerError(impossible);
        }
    }

    private FinalFields() {
    }

    static int getInt(Field field, Object target) throws IllegalAccessException {
        if (!field.equals(STAND_IN)) {
            return field.getInt(target);
        }
        Field targetField = (Field) target;
        int flags = targetField.getModifiers();
        return UNLOCKED.contains(key(targetField)) ? flags & ~Modifier.FINAL : flags;
    }

    static void setInt(Field field, Object target, int value) throws IllegalAccessException {
        if (!field.equals(STAND_IN)) {
            field.setInt(target, value);
            return;
        }
        Field targetField = (Field) target;
        if ((value & Modifier.FINAL) == 0) {
            UNLOCKED.add(key(targetField));
        } else {
            UNLOCKED.remove(key(targetField));
        }
    }

    static void set(Field field, Object target, Object value) throws IllegalAccessException {
        int flags = field.getModifiers();
        if (!Modifier.isStatic(flags) || !Modifier.isFinal(flags) || !UNLOCKED.contains(key(field))) {
            field.set(target, value);
            return;
        }
        try {
            // Field.set initialises the class first; a write before its initialiser ran would be lost
            Class.forName(field.getDeclaringClass().getName(), true, field.getDeclaringClass().getClassLoader());
            Field theUnsafe = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe");
            theUnsafe.setAccessible(true);
            Object unsafe = theUnsafe.get(null);
            Class<?> type = unsafe.getClass();
            Object base = type.getMethod("staticFieldBase", Field.class).invoke(unsafe, field);
            long offset = (Long) type.getMethod("staticFieldOffset", Field.class).invoke(unsafe, field);
            Class<?> kind = field.getType();
            String put = kind.isPrimitive() ? "put" + Character.toUpperCase(kind.getName().charAt(0))
                    + kind.getName().substring(1) + "Volatile" : "putObjectVolatile";
            Method write = type.getMethod(put, Object.class, long.class, kind.isPrimitive() ? kind : Object.class);
            write.invoke(unsafe, base, offset, value);
        } catch (ReflectiveOperationException error) {
            IllegalAccessException refused = new IllegalAccessException("cannot write static final " + field);
            refused.initCause(error);
            throw refused;
        }
    }

    private static String key(Field field) {
        return field.getDeclaringClass().getName() + "#" + field.getName();
    }
}
