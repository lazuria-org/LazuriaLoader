package lazuria.mods.stationapi.compat.screens;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;

/**
 * Rule {@code screens.creative-inventory} (docs/resolver/screen.md, "Screens"): each tick Aether puts its own
 * inventory, with the accessory slots, in the place of the game's. BHCreative's creative list is part of the game's
 * screen, so a creative world had none. A mod's tick that looks for the game's screen to replace it no longer finds
 * it while the creative list is open; the list's inventory tab closes the list, and Aether's screen comes as before.
 */
public final class CreativeInventory {
    /** The game's player inventory screen (Feather {@code SurvivalInventoryScreen}, official {@code ue}). */
    private static final String GAME = "net/minecraft/unmapped/C_85589673";
    /** ModLoader's two ticks of a mod, in a world and over a screen. */
    private static final String TICK = "OnTickInG";
    private static final String PLAYER = "f_28396371";
    private static final String MINECRAFT = "f_78495264";

    private CreativeInventory() {
    }

    /** A ModLoader mod asking in its tick whether the game's inventory gives way; null when it looks for none. */
    public static byte[] patch(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        boolean changed = false;
        for (MethodNode method : node.methods) {
            if (!method.name.startsWith(TICK)) {
                continue;
            }
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (insn.getOpcode() == Opcodes.INSTANCEOF && ((TypeInsnNode) insn).desc.equals(GAME)) {
                    method.instructions.set(insn, new MethodInsnNode(Opcodes.INVOKESTATIC,
                            CreativeInventory.class.getName().replace('.', '/'), "givesWay", "(Ljava/lang/Object;)Z",
                            false));
                    changed = true;
                }
            }
        }
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        return changed ? writer.toByteArray() : null;
    }

    /** Whether the open screen is the game's player inventory without BHCreative's list in it. */
    public static boolean givesWay(Object screen) {
        Class<?> game = screen == null ? null : type(screen.getClass(), GAME.replace('/', '.'));
        if (game == null) {
            return false;
        }
        try {
            Field tab = declared(game, "creative_normalGUI");
            Field field = tab == null ? null : declared(type(game, "net.minecraft.unmapped.C_85740840"), MINECRAFT);
            Object minecraft = field == null ? null : field.get(screen);
            Field held = minecraft == null ? null
                    : declared(type(minecraft.getClass(), "net.minecraft.client.Minecraft"), PLAYER);
            Object player = held == null ? null : held.get(minecraft);
            if (player == null || tab.getBoolean(screen)) {
                return true;
            }
            Method creative = player.getClass().getMethod("creative_isCreative");
            return !(Boolean) creative.invoke(player);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("screens.creative-inventory: " + error, error);
        }
    }

    private static Class<?> type(Class<?> from, String name) {
        Class<?> type = from;
        while (type != null && !type.getName().equals(name)) {
            type = type.getSuperclass();
        }
        return type;
    }

    /** A field by the name it was written with, or the one Mixin gave a mod's own. */
    private static Field declared(Class<?> type, String name) {
        for (Field field : type.getDeclaredFields()) {
            if (field.getName().equals(name) || field.getName().endsWith("$" + name)) {
                field.setAccessible(true);
                return field;
            }
        }
        return null;
    }
}
