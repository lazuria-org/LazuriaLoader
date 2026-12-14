package lazuli.loader.adapter.bridge125.api.fml.common;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Forge ModLoader's {@code ReflectionHelper}: a field by its index among the class's declared
 * fields, or by name. A mod names a game class's field as 1.2.5 declares it; the adapter hands over
 * the 1.2.5 fields of the game classes the mods pass here as class constants ({@link #table}), so
 * index and name reach the Beta field of the same meaning. A 1.2.5 field Beta lacks is refused when
 * it is reached. Other classes (the mods' own) are read as they are.
 */
public final class PrivateFields {
    /** Runtime class name to its 1.2.5 fields in declared order: {1.2.5 name, runtime owner, runtime name}. */
    private static final Map<String, List<String[]>> FIELDS = new HashMap<>();

    private PrivateFields() {
    }

    /** Lines {@code <runtime class>\t<index>\t<1.2.5 name>\t<runtime owner>.<runtime name> or ->}, in index order. */
    public static synchronized void table(List<String> lines) {
        for (String line : lines) {
            String[] f = line.split("\t");
            String[] target = f[3].equals("-") ? null : f[3].split("\\.");
            FIELDS.computeIfAbsent(f[0], k -> new ArrayList<>()).add(new String[] {f[2],
                target == null ? null : target[0], target == null ? null : target[1]});
        }
    }

    public static Object getPrivateValue(Class<?> type, Object instance, int index) {
        try {
            return field(type, index, null).get(instance);
        } catch (IllegalAccessException error) {
            throw new IllegalStateException(error);
        }
    }

    public static Object getPrivateValue(Class<?> type, Object instance, String name) {
        try {
            return field(type, -1, name).get(instance);
        } catch (IllegalAccessException error) {
            throw new IllegalStateException(error);
        }
    }

    public static void setPrivateValue(Class<?> type, Object instance, int index, Object value) {
        try {
            field(type, index, null).set(instance, value);
        } catch (IllegalAccessException error) {
            throw new IllegalStateException(error);
        }
    }

    public static void setPrivateValue(Class<?> type, Object instance, String name, Object value) {
        try {
            field(type, -1, name).set(instance, value);
        } catch (IllegalAccessException error) {
            throw new IllegalStateException(error);
        }
    }

    /** What stands for a 1.2.5 field Beta lacks in {@link #getDeclaredFields}: a static {@code Void}, always null. */
    private static final Void ABSENT = null;

    /**
     * A 1.2.5 mod's {@code type.getDeclaredFields()}: on a game class with a table, its 1.2.5 fields in
     * 1.2.5's order, each the Beta field of the same meaning. Where Beta has none stands the bridge's
     * {@code ABSENT}, a static {@code Void} field that reads null, so a mod indexing the array (CodeChickenCore)
     * finds 1.2.5's positions and a mod walking it (IC2, for a {@code File}) matches nothing there.
     */
    public static synchronized Field[] getDeclaredFields(Class<?> type) {
        List<String[]> fields = FIELDS.get(type.getName().replace('.', '/'));
        if (fields == null) {
            return type.getDeclaredFields();
        }
        Field[] out = new Field[fields.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = fields.get(i)[1] == null ? absent() : field(type, i, null);
        }
        return out;
    }

    private static Field absent() {
        try {
            Field field = PrivateFields.class.getDeclaredField("ABSENT");
            field.setAccessible(true);
            return field;
        } catch (NoSuchFieldException error) {
            throw new IllegalStateException(error);
        }
    }

    /** A 1.2.5 mod's {@code type.getDeclaredField(name)}: by its 1.2.5 name on a game class with a table. */
    public static synchronized Field getDeclaredField(Class<?> type, String name) throws NoSuchFieldException {
        List<String[]> fields = FIELDS.get(type.getName().replace('.', '/'));
        for (String[] f : fields == null ? new ArrayList<String[]>() : fields) {
            if (f[0].equals(name)) {
                return field(type, -1, name);
            }
        }
        return type.getDeclaredField(name);
    }

    private static synchronized Field field(Class<?> type, int index, String name) {
        List<String[]> fields = FIELDS.get(type.getName().replace('.', '/'));
        try {
            Field field;
            if (fields == null) {
                field = name == null ? type.getDeclaredFields()[index] : type.getDeclaredField(name);
            } else {
                String[] row = name == null && index >= 0 && index < fields.size() ? fields.get(index) : null;
                for (String[] f : name == null ? new ArrayList<String[]>() : fields) {
                    row = name.equals(f[0]) ? f : row;
                }
                if (row == null || row[1] == null) {
                    throw new IllegalStateException("1.2.5 bridge: the 1.2.5 field " + (name == null ? "#" + index
                            : name) + " of " + type.getName() + " is not on Beta 1.7.3");
                }
                field = Class.forName(row[1].replace('/', '.'), false, type.getClassLoader()).getDeclaredField(row[2]);
            }
            field.setAccessible(true);
            return field;
        } catch (ReflectiveOperationException | ArrayIndexOutOfBoundsException error) {
            throw new IllegalStateException("1.2.5 bridge: no field " + (name == null ? "#" + index : name) + " in "
                    + type.getName(), error);
        }
    }
}
