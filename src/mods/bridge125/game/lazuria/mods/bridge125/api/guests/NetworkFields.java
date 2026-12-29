package lazuria.mods.bridge125.api.guests;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import lazuria.mods.bridge125.api.ModLoader;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.world.World;

/**
 * The fields an IC2 block entity names for its players ({@code getNetworkedFields}: whether a machine works, a cable's
 * colour), which IC2's server build sends and its save data partly lacks. They follow the block entity's save data to
 * each guest on the bridge's own channel; the guest sets them and tells the block entity ({@code onNetworkUpdate}).
 */
public final class NetworkFields {
    public static final String CHANNEL = "Lazuria125Fields";
    // looked up once a class: every changed block entity is asked, and most name no fields
    private static final ClassValue<Method> NAMED = lookup("getNetworkedFields");
    private static final ClassValue<Method> TOLD = lookup("onNetworkUpdate", String.class);
    private static final ClassValue<Map<String, Field>> FIELDS = new ClassValue<Map<String, Field>>() {
        @Override
        protected Map<String, Field> computeValue(Class<?> type) {
            return new ConcurrentHashMap<>();
        }
    };

    private NetworkFields() {
    }

    /** The channel and data of a block entity's fields, or null when it names none. */
    public static Object[] payload(BlockEntity entity) throws ReflectiveOperationException, IOException {
        Method named = NAMED.get(entity.getClass());
        if (named == null) {
            return null;
        }
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        out.writeInt(entity.x);
        out.writeInt(entity.y);
        out.writeInt(entity.z);
        for (Object name : named(entity)) {
            Field field = field(entity, (String) name);
            Object value = field == null ? null : field.get(entity);
            if (value instanceof Boolean || value instanceof Number || value instanceof String) {
                out.writeUTF((String) name);
                out.writeUTF(String.valueOf(value));
            }
        }
        return new Object[] {CHANNEL, bytes.toByteArray()};
    }

    /** The names a block entity gives, on the host and on the guest alike (rule {@code guest.host-fields}); null for none. */
    static Set<Object> named(Object entity) throws ReflectiveOperationException {
        Method named = NAMED.get(entity.getClass());
        if (named == null) {
            return null;
        }
        Set<Object> names = new LinkedHashSet<>((List<?>) named.invoke(entity));
        names.add("active"); // the mass fabricator leaves out that it works, and sends it by name as it changes
        return names;
    }

    /** Whether the wire's text can be the field's value: a number, a flag or a text of the object's own. */
    static boolean plain(Field field) {
        Class<?> type = field.getType();
        return !Modifier.isStatic(field.getModifiers()) && !Modifier.isFinal(field.getModifiers()) && (type == String.class
                || type == boolean.class || type == byte.class || type == short.class || type == int.class
                || type == float.class);
    }

    /** On a guest: the fields set in its block entity there. */
    public static void received(byte[] data) throws ReflectiveOperationException, IOException {
        World world = ModLoader.getMinecraftInstance().world;
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(data));
        int x = in.readInt();
        int y = in.readInt();
        int z = in.readInt();
        BlockEntity entity = world == null ? null : world.getBlockEntity(x, y, z);
        Set<Object> names = entity == null ? null : named(entity);
        while (names != null && in.available() > 0) {
            String name = in.readUTF();
            String text = in.readUTF();
            Field field = names.contains(name) ? field(entity, name) : null;
            if (field == null || !plain(field)) {
                continue; // a host sets what the block entity itself names for its players, and nothing else of it
            }
            field.set(entity, value(field.getType(), text));
            Method told = TOLD.get(entity.getClass());
            if (told != null) {
                told.invoke(entity, name);
            }
        }
    }

    private static Object value(Class<?> type, String text) {
        return type == boolean.class ? (Object) Boolean.valueOf(text) : type == byte.class ? (Object) Byte.valueOf(text)
                : type == short.class ? (Object) Short.valueOf(text) : type == int.class ? (Object) Integer.valueOf(text)
                : type == float.class ? (Object) Float.valueOf(text) : text;
    }

    private static ClassValue<Method> lookup(String name, Class<?>... takes) {
        return new ClassValue<Method>() {
            @Override
            protected Method computeValue(Class<?> type) {
                try {
                    Method method = type.getMethod(name, takes);
                    method.setAccessible(true);
                    return method;
                } catch (NoSuchMethodException none) {
                    return null;
                }
            }
        };
    }

    private static Field field(Object target, String name) {
        return FIELDS.get(target.getClass()).computeIfAbsent(name, wanted -> declared(target.getClass(), wanted));
    }

    private static Field declared(Class<?> type, String name) {
        for (Class<?> at = type; at != null; at = at.getSuperclass()) {
            try {
                Field field = at.getDeclaredField(name);
                field.setAccessible(true);
                return field;
            } catch (NoSuchFieldException none) {
                // a parent may declare it
            }
        }
        return null;
    }
}
