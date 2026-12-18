package lazuli.loader.adapter.stationapi.compat;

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
 * Rule {@code screens.new-world-buttons} (loader/docs/RESOLVER.md, "Screens"): two ecosystems' mods lay out the screen
 * that makes a world. One moves the game's buttons to the bottom edge (MangoPack's world settings), another adds its
 * own for the game's layout (Hardcore's), and on a low window the second lies over "Create New World". The game gives
 * a click to each button under it: the world starts, then the second button's action runs on the screen already left
 * and Aether's copy takes the player away, which ends the game. Here a button that covers an earlier one moves to a
 * free place in a row of the screen's buttons, as wide as it was or as half a row. Without a free place it stays.
 */
public final class CoveredButtons {
    /** The game's screen that makes a world (Feather {@code CreateWorldScreen}, official {@code oo}). */
    static final String SCREEN = "net/minecraft/unmapped/C_90716798";
    private static final String RENDER = "m_93956703";
    private static final int GAP = 4;
    /** The width of the game's half button. */
    private static final int HALF = 98;

    private CoveredButtons() {
    }

    /** The screen asking before it draws its buttons, when each mod has laid them out; null without its drawing. */
    static byte[] patch(byte[] bytes) {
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
            for (int i = 1; i < places.size(); i++) {
                int[] free = covers(places.get(i), places.subList(0, i)) ? free(places, i, width) : null;
                if (free != null) {
                    places.set(i, free);
                    field(widget(shown.get(i)), "f_99054304").setInt(shown.get(i), free[0]);
                    field(widget(shown.get(i)), "f_24716782").setInt(shown.get(i), free[1]);
                    field(widget(shown.get(i)), "f_64784750").setInt(shown.get(i), free[2]);
                }
            }
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("screens.new-world-buttons: " + error, error);
        }
    }

    /** A free place (x, y, width, height) for the button at {@code moved}, beside another one; null without any. */
    static int[] free(List<int[]> places, int moved, int width) {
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

    static boolean covers(int[] place, List<int[]> others) {
        for (int[] other : others) {
            if (place[0] < other[0] + other[2] && other[0] < place[0] + place[2] && place[1] < other[1] + other[3]
                    && other[1] < place[1] + place[3]) {
                return true;
            }
        }
        return false;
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
