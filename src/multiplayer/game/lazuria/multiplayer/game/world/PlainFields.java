package lazuria.multiplayer.game.world;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.block.entity.BlockEntity;

/**
 * The fields the {@link BlockEntityFields} mirror carries: the plain fields (primitives and strings, not
 * static, not final) of a block entity class and its superclasses below the game's block entity class,
 * each class's sorted by name and type, at most {@link #MAX}, so the host and a guest number them alike.
 */
public final class PlainFields {
    static final int MAX = 64;
    private static final Map<Class<?>, Field[]> FIELDS = new HashMap<>();

    private PlainFields() {
    }

    /** The plain fields below the game's block entity class, in an order both sides compute alike. */
    static synchronized Field[] of(Class<?> type) {
        Field[] cached = FIELDS.get(type);
        if (cached != null) {
            return cached;
        }
        cached = collect(type, c -> true);
        FIELDS.put(type, cached);
        return cached;
    }

    private static Field[] collect(Class<?> type, java.util.function.Predicate<Class<?>> own) {
        List<Field> out = new ArrayList<>();
        for (Class<?> c = type; c != null && c != BlockEntity.class && c != Object.class; c = c.getSuperclass()) {
            if (!own.test(c)) {
                continue;
            }
            Field[] declared = c.getDeclaredFields();
            Arrays.sort(declared, Comparator.comparing(f -> f.getName() + " " + f.getType().getName()));
            for (Field f : declared) {
                int m = f.getModifiers();
                if (!Modifier.isStatic(m) && !Modifier.isFinal(m) && plain(f.getType()) && out.size() < MAX) {
                    f.setAccessible(true);
                    out.add(f);
                }
            }
        }
        return out.toArray(new Field[0]);
    }

    private static boolean plain(Class<?> t) {
        return t.isPrimitive() || t == String.class;
    }

    /** The plain fields of those classes of the entity's that {@code own} names, in the same order. */
    public static Field[] of(Class<?> type, java.util.function.Predicate<Class<?>> own) {
        return collect(type, own);
    }

    static Class<?>[] types(Field[] fields) {
        return Arrays.stream(fields).map(Field::getType).toArray(Class<?>[]::new);
    }

    /** The values of all of them as raw bits, 0 for a text. */
    static long[] bits(Field[] fields, Object be) {
        long[] bits = new long[fields.length];
        try {
            for (int i = 0; i < fields.length; i++) {
                bits[i] = fields[i].getType() == String.class ? 0 : bits(fields[i], fields[i].getType(), be);
            }
        } catch (IllegalAccessException error) {
            throw new IllegalStateException(error);
        }
        return bits;
    }

    /** A primitive field's value as raw bits (floating point by its bit pattern). */
    public static long bits(Field f, Class<?> t, Object be) throws IllegalAccessException {
        if (t == int.class) {
            return f.getInt(be);
        } else if (t == boolean.class) {
            return f.getBoolean(be) ? 1 : 0;
        } else if (t == float.class) {
            return Float.floatToRawIntBits(f.getFloat(be));
        } else if (t == double.class) {
            return Double.doubleToRawLongBits(f.getDouble(be));
        } else if (t == long.class) {
            return f.getLong(be);
        } else if (t == byte.class) {
            return f.getByte(be);
        } else if (t == short.class) {
            return f.getShort(be);
        }
        return f.getChar(be);
    }
}
