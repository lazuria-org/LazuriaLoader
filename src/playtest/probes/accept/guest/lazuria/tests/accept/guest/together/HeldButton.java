package lazuria.tests.accept.guest.together;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The guest's mouse button held down on a block. No button is down in a headless client, so the game's own tick lets
 * go of the block each time and a dig never passed its first tick: what the interaction manager knew of the dig is put
 * back before each tick of it, as if the game had seen the button held.
 */
final class HeldButton {
    private final Map<Field, Object> dig = new LinkedHashMap<>();

    /** Notes the dig as the manager holds it now. */
    void hold(Object manager) {
        dig.clear();
        for (Class<?> type = manager.getClass(); type != Object.class; type = type.getSuperclass()) {
            for (Field field : type.getDeclaredFields()) {
                if (field.getType().isPrimitive() && !Modifier.isStatic(field.getModifiers())) {
                    field.setAccessible(true);
                    try {
                        dig.put(field, field.get(manager));
                    } catch (IllegalAccessException error) {
                        throw new IllegalStateException(error);
                    }
                }
            }
        }
    }

    /** Gives the manager its dig back. */
    void press(Object manager) {
        for (Map.Entry<Field, Object> known : dig.entrySet()) {
            try {
                known.getKey().set(manager, known.getValue());
            } catch (IllegalAccessException error) {
                throw new IllegalStateException(error);
            }
        }
    }
}
