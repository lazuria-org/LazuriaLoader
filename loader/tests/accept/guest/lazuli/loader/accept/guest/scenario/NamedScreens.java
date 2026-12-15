package lazuli.loader.accept.guest.scenario;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.widget.ButtonWidget;

/** A screen's buttons, pressed by reflection: 1.2.5 keeps a screen's button list and handler protected. */
final class NamedScreens {
    private NamedScreens() {
    }

    /** Presses the open screen's button of that id, as a click on it does; false when it has none. */
    static boolean button(Minecraft mc, int id) {
        if (mc.screen == null) {
            return false;
        }
        try {
            for (java.lang.reflect.Field field : net.minecraft.client.gui.screen.Screen.class.getDeclaredFields()) {
                if (field.getType() == List.class) {
                    field.setAccessible(true);
                    for (Object o : (List<?>) field.get(mc.screen)) {
                        if (o instanceof ButtonWidget && ((ButtonWidget) o).id == id) {
                            return press(mc, (ButtonWidget) o);
                        }
                    }
                }
            }
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
        return false;
    }

    /** The screen's own button handler, which 1.2.5 keeps protected: the nearest class of the screen that has one. */
    private static boolean press(Minecraft mc, ButtonWidget button) throws ReflectiveOperationException {
        for (Class<?> type = mc.screen.getClass(); type != null; type = type.getSuperclass()) {
            for (java.lang.reflect.Method method : type.getDeclaredMethods()) {
                if (method.getParameterTypes().length == 1 && method.getParameterTypes()[0] == ButtonWidget.class
                        && method.getReturnType() == void.class) {
                    method.setAccessible(true);
                    method.invoke(mc.screen, button);
                    return true;
                }
            }
        }
        return false;
    }
}
