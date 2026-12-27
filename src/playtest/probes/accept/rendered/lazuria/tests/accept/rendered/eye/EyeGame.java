package lazuria.tests.accept.rendered.eye;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** What the running game shows, read from its fields: the open screen, its buttons and slots, the player. */
final class EyeGame {
    private static final String PROOF = "lazuria.multiplayer.game.proof.ProofScript";
    private final EyeNames names;
    private Object game;

    EyeGame(EyeNames names) {
        this.names = names;
    }

    /** The game object, once it exists. */
    Object game() {
        if (game == null) {
            try {
                Class<?> type = Class.forName("net.minecraft.client.Minecraft", false, loader());
                for (Field field : type.getDeclaredFields()) {
                    if (field.getType() == type && java.lang.reflect.Modifier.isStatic(field.getModifiers())) {
                        field.setAccessible(true);
                        game = field.get(null);
                    }
                }
            } catch (ReflectiveOperationException error) {
                return null;
            }
        }
        return game;
    }

    static ClassLoader loader() {
        ClassLoader context = Thread.currentThread().getContextClassLoader();
        return context == null ? EyeGame.class.getClassLoader() : context;
    }

    Object screen() {
        return names.get(game(), "screen");
    }

    EyeWorld world() {
        return new EyeWorld(names, game());
    }

    boolean inWorld() {
        return names.get(game(), "player") != null && names.get(game(), "world") != null;
    }

    double[] place() {
        Object player = names.get(game(), "player");
        return new double[] {(Double) names.get(player, "x"), (Double) names.get(player, "y"), (Double) names.get(player, "z")};
    }

    String screenName() {
        Object screen = screen();
        return screen == null ? "none" : names.readable(screen.getClass());
    }

    /** Pixels per GUI unit: the game's own rule, the largest scale that leaves 320 by 240 units. */
    int scale(int width, int height) {
        int asked = names.number(names.get(game(), "options"), "guiScale");
        int limit = asked == 0 ? 1000 : asked;
        int scale = 1;
        while (scale < limit && width / (scale + 1) >= 320 && height / (scale + 1) >= 240) {
            scale++;
        }
        return scale;
    }

    /** The open screen's buttons: {@code {x, y, width, height}} and the label. */
    List<Object[]> buttons() {
        List<Object[]> out = new ArrayList<>();
        Object list = names.get(screen(), "buttons");
        for (Object b : list instanceof List ? new ArrayList<Object>((List<?>) list) : Collections.emptyList()) {
            out.add(new Object[] {names.number(b, "x"), names.number(b, "y"), names.number(b, "width"),
                    names.number(b, "height"), String.valueOf(names.get(b, "message")), names.get(b, "visible"),
                    b.getClass().getName()});
        }
        return out;
    }

    /** The centre of a slot of the open menu, in GUI units. */
    int[] slot(int index) {
        Object screen = screen();
        Object slot = ((List<?>) names.get(names.get(screen, "menu"), "slots")).get(index);
        int left = (names.number(screen, "width") - names.number(screen, "backgroundWidth")) / 2;
        int top = (names.number(screen, "height") - names.number(screen, "backgroundHeight")) / 2;
        return new int[] {left + names.number(slot, "x") + 8, top + names.number(slot, "y") + 8};
    }

    /** One line per fact: the screen and its class chain, sizes, buttons, slots, where the player is. */
    List<String> describe() {
        List<String> out = new ArrayList<>();
        Object screen = screen();
        out.add("screen " + screenName());
        for (Class<?> c = screen == null ? null : screen.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            out.add("  class " + c.getName() + " = " + names.readable(c));
        }
        out.add("  size " + names.number(screen, "width") + "x" + names.number(screen, "height") + " background "
                + names.number(screen, "backgroundWidth") + "x" + names.number(screen, "backgroundHeight"));
        for (Object[] b : buttons()) {
            out.add("  button " + b[0] + "," + b[1] + " " + b[2] + "x" + b[3] + " '" + b[4] + "' visible=" + b[5] + " "
                    + b[6]);
        }
        Object slots = names.get(names.get(screen, "menu"), "slots");
        for (Object s : slots instanceof List ? (List<?>) slots : Collections.emptyList()) {
            out.add("  slot " + names.number(s, "id") + " at " + names.number(s, "x") + "," + names.number(s, "y") + " "
                    + s.getClass().getName());
        }
        Object player = names.get(game(), "player");
        if (player != null) {
            out.add("  player " + names.get(player, "x") + " " + names.get(player, "y") + " " + names.get(player, "z")
                    + " yaw " + names.get(player, "yaw") + " pitch " + names.get(player, "pitch"));
        }
        return out;
    }

    /** The value at a path of readable field names from the game object: {@code options.hideGui}; of a list's items. */
    Object value(String path) {
        Object at = game();
        for (String name : path.split("\\.")) {
            if (at instanceof List) {
                List<Object> each = new ArrayList<>();
                for (Object item : (List<?>) at) {
                    each.add(step(item, name));
                }
                at = each;
            } else {
                at = step(at, name);
            }
        }
        return at instanceof Object[] ? java.util.Arrays.toString((Object[]) at) : at;
    }

    private Object step(Object at, String name) {
        if (name.startsWith("@")) {
            try {
                return Class.forName(name.substring(1).replace('/', '.'), true, loader());
            } catch (ClassNotFoundException absent) {
                throw new IllegalArgumentException(absent);
            }
        }
        if (at != null && at.getClass().isArray()) {
            return java.lang.reflect.Array.get(at, Integer.parseInt(name));
        }
        return name.equals("class") ? at == null ? null : at.getClass().getName() : names.get(at, name);
    }

    /** One action of the loader's proof script ({@code docs/reference/host.md}), at once. */
    void proof(String action) {
        try {
            Class<?> type = Class.forName(PROOF, true, loader());
            java.lang.reflect.Constructor<?> make = type.getDeclaredConstructor(List.class);
            make.setAccessible(true);
            Object script = make.newInstance(Collections.singletonList("0 " + action));
            for (Method method : type.getDeclaredMethods()) {
                if (method.getName().equals("tick")) {
                    method.setAccessible(true);
                    method.invoke(script, game(), 1L);
                }
            }
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("proof " + action, error);
        }
    }
}
