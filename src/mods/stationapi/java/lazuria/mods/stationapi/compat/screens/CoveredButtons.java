package lazuria.mods.stationapi.compat.screens;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Rule {@code screens.new-world-buttons} (docs/resolver/screen.md, "Screens"): two ecosystems' mods lay out the screen
 * that makes a world. One moves the game's buttons to the bottom edge (a classic pack's world settings), another adds its
 * own for the game's layout (Hardcore's), and on a low window the second lies over "Create New World". The game gives
 * a click to each button under it: the world starts, then the second button's action runs on the screen already left
 * and Aether's copy takes the player away, which ends the game. Here a button that covers an earlier one moves to a
 * free place in a row of the screen's buttons, as wide as it was or as half a row. Without a free place it stays.
 *
 * <p>Rule {@code screens.halved-button}: BetaLAN halves the pause menu's "Options" for its "Open to LAN", a whole row
 * on the game's layout. A classic pack's copy has "Options" on half a row already, and neither text fits its quarter. The
 * first button gets its half back and the second a row of its own under the last one.
 */
public final class CoveredButtons {
    /** The game's screen that makes a world (Feather {@code CreateWorldScreen}, official {@code oo}). */
    public static final String SCREEN = "net/minecraft/unmapped/C_90716798";
    /** The game's pause menu (Feather {@code GameMenuScreen}, official {@code oz}). */
    static final String PAUSE = "net/minecraft/unmapped/C_55401126";
    public static final java.util.Set<String> SCREENS = new TreeSet<>(java.util.Arrays.asList(SCREEN, PAUSE));
    private static final String RENDER = "m_93956703";
    private static final int GAP = 4;
    /** The width of the game's half button. */
    private static final int HALF = 98;

    private CoveredButtons() {
    }

    /** The screen asking before it draws its buttons, when each mod has laid them out; null without its drawing. */
    public static byte[] patch(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        boolean changed = false;
        for (MethodNode method : node.methods) {
            if (method.name.equals(RENDER) && method.desc.equals("(IIF)V")) {
                method.instructions.insert(new MethodInsnNode(Opcodes.INVOKESTATIC,
                        CoveredButtons.class.getName().replace('.', '/'), "uncover", "(Ljava/lang/Object;)V", false));
                method.instructions.insert(new VarInsnNode(Opcodes.ALOAD, 0));
                changed = true;
            }
        }
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        return changed ? writer.toByteArray() : null;
    }

    /** Moves each button of the screen that covers an earlier one. */
    public static void uncover(Object screen) {
        try {
            Class<?> type = Class.forName("net.minecraft.unmapped.C_85740840", true, screen.getClass().getClassLoader());
            List<?> buttons = (List<?>) field(type, "f_78519977").get(screen);
            List<int[]> places = new ArrayList<>();
            List<Object> shown = new ArrayList<>();
            for (Object button : buttons) {
                if (field(widget(button), "f_59331544").getBoolean(button)) {
                    shown.add(button);
                    places.add(new int[] {number(button, "f_99054304"), number(button, "f_24716782"),
                        number(button, "f_64784750"), number(button, "f_00173992")});
                }
            }
            int width = field(type, "f_05230747").getInt(screen);
            int height = field(type, "f_07021018").getInt(screen);
            for (int i = 1; i < places.size(); i++) {
                int[] free = covers(places.get(i), places.subList(0, i)) ? free(places, i, width) : null;
                if (free != null) {
                    places.set(i, place(shown.get(i), free));
                }
                for (int cut = 0; cut < i; cut++) {
                    int[][] whole = whole(places, cut, i, height);
                    if (whole != null) {
                        places.set(cut, place(shown.get(cut), whole[0]));
                        places.set(i, place(shown.get(i), whole[1]));
                    }
                }
            }
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("screens.new-world-buttons: " + error, error);
        }
    }

    /** The place of both a button cut in two and, second, the new row of the one it made room for; null for others. */
    public static int[][] whole(List<int[]> places, int first, int second, int height) {
        int[] left = places.get(first);
        int[] right = places.get(second);
        if (left[1] != right[1] || left[2] != right[2] || left[2] >= HALF - 2 * GAP || right[0] < left[0]
                || right[0] > left[0] + left[2] + GAP) {
            return null;
        }
        int[] last = left;
        for (int[] place : places) {
            last = place[1] > last[1] ? place : last;
        }
        int[] row = {last[0], last[1] + last[3] + GAP, last[2], last[3]};
        return row[1] + row[3] > height || covers(row, places) ? null
                : new int[][] {{left[0], left[1], Math.min(HALF, right[0] + right[2] - left[0]), left[3]}, row};
    }

    /** A free place (x, y, width, height) for the button at {@code moved}, beside another one; null without any. */
    public static int[] free(List<int[]> places, int moved, int width) {
        int[] button = places.get(moved);
        List<int[]> others = new ArrayList<>(places);
        others.remove(moved);
        TreeSet<Integer> rows = new TreeSet<>();
        others.stream().filter(other -> other[2] >= HALF).forEach(other -> rows.add(other[1])); // not an icon's row
        for (int wide : new int[] {button[2], HALF}) {
            for (int row : rows) {
                for (int[] other : others) {
                    for (int x : new int[] {other[0] + other[2] + GAP, other[0] - GAP - wide}) {
                        int[] place = {x, row, wide, button[3]};
                        if (wide <= button[2] && x >= GAP && x + wide <= width - GAP && !covers(place, others)) {
                            return place;
                        }
                    }
                }
            }
        }
        return null;
    }

    public static boolean covers(int[] place, List<int[]> others) {
        for (int[] other : others) {
            if (place[0] < other[0] + other[2] && other[0] < place[0] + place[2] && place[1] < other[1] + other[3]
                    && other[1] < place[1] + place[3]) {
                return true;
            }
        }
        return false;
    }

    private static int[] place(Object button, int[] place) throws ReflectiveOperationException {
        field(widget(button), "f_99054304").setInt(button, place[0]);
        field(widget(button), "f_24716782").setInt(button, place[1]);
        field(widget(button), "f_64784750").setInt(button, place[2]);
        return place;
    }

    private static Class<?> widget(Object button) throws ClassNotFoundException {
        return Class.forName("net.minecraft.unmapped.C_85125467", true, button.getClass().getClassLoader());
    }

    private static int number(Object button, String name) throws ReflectiveOperationException {
        return field(widget(button), name).getInt(button);
    }

    private static Field field(Class<?> type, String name) throws NoSuchFieldException {
        Field field = type.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }
}
