package lazuria.multiplayer.game.world;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import net.minecraft.block.entity.SignBlockEntity;

/**
 * A sign's one edit, as the official server keeps it: a sign is editable when placed, not when read
 * from a save, and its first edit locks it; a later edit is refused and logged (rule signs.edit-once).
 * The game's sign keeps the same flag but has no accessor, so it is reached by its type: the one
 * boolean the sign declares.
 */
public final class Signs {
    private static final Field EDITABLE = editableField();

    private Signs() {
    }

    public static boolean editable(SignBlockEntity sign) {
        try {
            return EDITABLE.getBoolean(sign);
        } catch (IllegalAccessException error) {
            throw new IllegalStateException(error);
        }
    }

    public static void lock(SignBlockEntity sign) {
        try {
            EDITABLE.setBoolean(sign, false);
        } catch (IllegalAccessException error) {
            throw new IllegalStateException(error);
        }
    }

    private static Field editableField() {
        for (Field f : SignBlockEntity.class.getDeclaredFields()) {
            if (f.getType() == boolean.class && !Modifier.isStatic(f.getModifiers())) {
                f.setAccessible(true);
                return f;
            }
        }
        throw new IllegalStateException("the sign's editable flag is missing");
    }
}
