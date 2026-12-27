package lazuria.tests.accept.guest.scenario;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;

/** A screen's buttons, mouse and keys by reflection: 1.2.5 keeps a screen's button list and handlers protected. */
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

    /** Clicks the open screen that far from its middle, where a menu's window stands. */
    static boolean mouse(Minecraft mc, int fromMiddleX, int fromMiddleY, int button) {
        return mc.screen != null && call(mc.screen, new Class<?>[] {int.class, int.class, int.class},
                mc.screen.width / 2 + fromMiddleX, mc.screen.height / 2 + fromMiddleY, button);
    }

    static boolean key(Minecraft mc, int code, char typed) {
        return mc.screen != null && call(mc.screen, new Class<?>[] {char.class, int.class}, typed, code);
    }

    /** The screen's handler of those parameters, by the name {@link Named} has for it in this game. */
    private static boolean call(Screen screen, Class<?>[] takes, Object... values) {
        try {
            for (java.lang.reflect.Method named : Named.class.getDeclaredMethods()) {
                if (java.util.Arrays.equals(named.getParameterTypes(), takes)) {
                    for (Class<?> type = screen.getClass(); type != null; type = type.getSuperclass()) {
                        for (java.lang.reflect.Method method : type.getDeclaredMethods()) {
                            if (method.getName().equals(named.getName())
                                    && java.util.Arrays.equals(method.getParameterTypes(), takes)) {
                                method.setAccessible(true);
                                method.invoke(screen, values);
                                return true;
                            }
                        }
                    }
                }
            }
        } catch (java.lang.reflect.InvocationTargetException error) {
            throw error.getCause() instanceof RuntimeException ? (RuntimeException) error.getCause()
                    : new IllegalStateException(error.getCause());
        } catch (IllegalAccessException error) {
            throw new IllegalStateException(error);
        }
        return false;
    }

    /** Overrides the two protected handlers, so its own methods carry the names each game gives them. */
    private static final class Named extends Screen {
        @Override
        public void mouseClicked(int x, int y, int button) {
        }

        @Override
        public void keyPressed(char typed, int code) {
        }
    }
}
