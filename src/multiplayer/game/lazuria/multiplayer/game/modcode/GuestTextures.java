package lazuria.multiplayer.game.modcode;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.render.texture.TextureManager;

/**
 * The host's texture manager while a guest's player context runs. Code written for "the local
 * player" also changes what that client draws: a dimension mod swaps the terrain texture when its
 * player enters or dies (a guest's death on the Moon mod resets the terrain texture to the Earth's),
 * and on the host that swaps the host's own display. During a
 * guest's context the game's texture manager is a copy of the host's: the same class (mods that
 * replaced it keep their type), the same textures, its own name and id maps, so what a guest's code
 * changes there stays out of the host's frame. The copy is built once and kept for every guest.
 */
public final class GuestTextures {
    private static TextureManager copy;
    private static boolean unavailable;

    private GuestTextures() {
    }

    /** The texture manager a guest's context uses, or the host's when no copy can be made. */
    public static TextureManager forGuests(Minecraft mc) {
        TextureManager own = mc.textureManager;
        if (copy != null || unavailable || own == null) {
            return copy != null ? copy : own;
        }
        try {
            copy = clone(own);
        } catch (ReflectiveOperationException | RuntimeException error) {
            unavailable = true;
            return own;
        }
        return copy;
    }

    /** A shallow copy of the manager with its own maps (copies of the host's). */
    private static TextureManager clone(TextureManager own) throws ReflectiveOperationException {
        Field unsafeField = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe");
        unsafeField.setAccessible(true);
        Object unsafe = unsafeField.get(null);
        TextureManager out = (TextureManager) unsafe.getClass().getMethod("allocateInstance", Class.class)
                .invoke(unsafe, own.getClass());
        for (Class<?> c = own.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            for (Field f : c.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers())) {
                    continue;
                }
                f.setAccessible(true);
                Object value = f.get(own);
                if (value instanceof HashMap) {
                    value = new HashMap<>((Map<?, ?>) value);
                }
                set(unsafe, f, out, value);
            }
        }
        return out;
    }

    /** Sets a field, final ones included (through the same unsafe the copy was allocated with). */
    private static void set(Object unsafe, Field f, Object target, Object value) throws ReflectiveOperationException {
        if (!Modifier.isFinal(f.getModifiers())) {
            f.set(target, value);
            return;
        }
        long offset = (Long) unsafe.getClass().getMethod("objectFieldOffset", Field.class).invoke(unsafe, f);
        Class<?> t = f.getType();
        String put = !t.isPrimitive() ? "putObject" : "put" + Character.toUpperCase(t.getName().charAt(0))
                + t.getName().substring(1);
        Class<?> arg = t.isPrimitive() ? t : Object.class;
        unsafe.getClass().getMethod(put, Object.class, long.class, arg).invoke(unsafe, target, offset, value);
    }
}
