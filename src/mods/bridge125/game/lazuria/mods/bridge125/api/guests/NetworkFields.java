package lazuria.mods.bridge125.api.guests;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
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

    private NetworkFields() {
    }

    /** The channel and data of a block entity's fields, or null when it names none. */
    public static Object[] payload(BlockEntity entity) throws ReflectiveOperationException, IOException {
        Method named = method(entity, "getNetworkedFields");
        if (named == null) {
            return null;
        }
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        out.writeInt(entity.x);
        out.writeInt(entity.y);
        out.writeInt(entity.z);
        Set<Object> names = new LinkedHashSet<>((List<?>) named.invoke(entity));
        names.add("active"); // the mass fabricator leaves out that it works, and sends it by name as it changes
        for (Object name : names) {
            Field field = field(entity, (String) name);
            Object value = field == null ? null : field.get(entity);
            if (value instanceof Boolean || value instanceof Number || value instanceof String) {
                out.writeUTF((String) name);
                out.writeUTF(String.valueOf(value));
            }
        }
        return new Object[] {CHANNEL, bytes.toByteArray()};
    }

    /** On a guest: the fields set in its block entity there. */
    public static void received(byte[] data) throws ReflectiveOperationException, IOException {
        World world = ModLoader.getMinecraftInstance().world;
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(data));
        int x = in.readInt();
        int y = in.readInt();
        int z = in.readInt();
        BlockEntity entity = world == null ? null : world.getBlockEntity(x, y, z);
        while (entity != null && in.available() > 0) {
            String name = in.readUTF();
            String text = in.readUTF();
            Field field = field(entity, name);
            if (field == null) {
                continue;
            }
            field.set(entity, value(field.getType(), text));
            Method told = method(entity, "onNetworkUpdate", String.class);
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

    private static Method method(Object target, String name, Class<?>... takes) {
        try {
            Method method = target.getClass().getMethod(name, takes);
            method.setAccessible(true);
            return method;
        } catch (NoSuchMethodException none) {
            return null;
        }
    }

    private static Field field(Object target, String name) {
        for (Class<?> at = target.getClass(); at != null; at = at.getSuperclass()) {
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
