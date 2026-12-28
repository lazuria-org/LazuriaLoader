package lazuria.multiplayer.modcode;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Supplier;
import lazuria.api.AdapterContext;
import lazuria.api.Mappings;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * A block a mod's code sets with the game's quiet setters, which tell no listener of the world (rule
 * {@code blocks.quiet-mod-set}). In single player it shows with the next redraw about it, so its author never missed the
 * word; a server goes by the listeners, and MineColony's town hall set a chest beside itself that no guest ever saw.
 * Such a call in a mod's class sets the block and tells the host. The game's own classes keep theirs, which the official
 * server tells nobody of either.
 */
public final class ModQuietSets {
    /** Sets the block as the game's quiet setter does, and lets the guests hear of it. */
    public interface Setter {
        boolean set(Object world, int x, int y, int z, int id);

        boolean set(Object world, int x, int y, int z, int id, int metadata);
    }

    /** The game's side, made at the first such call: no game class loads before its time. */
    private static Supplier<Setter> maker;
    private static volatile Setter game;

    private static final String SELF = "lazuria/multiplayer/modcode/ModQuietSets";
    private static final String WORLD = "net/minecraft/unmapped/C_64041439";

    private ModQuietSets() {
    }

    private static Setter game() {
        Setter setter = game;
        if (setter == null) {
            setter = maker.get();
            game = setter;
        }
        return setter;
    }

    /** The rewritten call without metadata. */
    public static boolean set(Object world, int x, int y, int z, int id) {
        return game().set(world, x, y, z, id);
    }

    /** The rewritten call with metadata. */
    public static boolean set(Object world, int x, int y, int z, int id, int metadata) {
        return game().set(world, x, y, z, id, metadata);
    }

    public static void register(AdapterContext context, Supplier<Setter> setter) {
        maker = setter;
        Mappings names = context.mappings();
        String world = names.mapClass("intermediary", WORLD);
        Set<String> setters = new HashSet<>();
        setters.add(names.mapMethod("intermediary", WORLD, "m_09487374", "(IIII)Z") + "(IIII)Z");
        setters.add(names.mapMethod("intermediary", WORLD, "m_54008700", "(IIIII)Z") + "(IIIII)Z");
        NetworkWorldTest.register(context, "mod-quiet-set", (name, bytes) -> rewrite(bytes, world,
                Collections.unmodifiableSet(setters)), world);
    }

    /** A mod class with each virtual call of the world's {@code setters} (name and descriptor) rewritten, else null. */
    public static byte[] rewrite(byte[] bytes, String world, Set<String> setters) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        boolean changed = false;
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (insn.getOpcode() != Opcodes.INVOKEVIRTUAL) {
                    continue;
                }
                MethodInsnNode call = (MethodInsnNode) insn;
                if (call.owner.equals(world) && setters.contains(call.name + call.desc)) {
                    method.instructions.set(insn, new MethodInsnNode(Opcodes.INVOKESTATIC, SELF, "set",
                            "(Ljava/lang/Object;" + call.desc.substring(1), false));
                    changed = true;
                }
            }
        }
        if (!changed) {
            return null;
        }
        ClassWriter out = new ClassWriter(0);
        node.accept(out);
        return out.toByteArray();
    }
}
