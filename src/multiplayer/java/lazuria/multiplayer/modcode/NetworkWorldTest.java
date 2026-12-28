package lazuria.multiplayer.modcode;

import java.nio.charset.StandardCharsets;
import lazuria.api.AdapterContext;
import lazuria.api.ClassTransform;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;

/**
 * A mod's test of whether a world is a network client's (rule {@code menus.replay-single-player}). A
 * single-player mod asks it before opening a menu ({@code world instanceof} the multiplayer world: in a
 * network world the server opens it). A guest replays the action that opened a menu on the host as single
 * player runs it, and during that replay the answer is no, as in single player, so the mod's own screen
 * opens. Outside a replay the test is the original one.
 */
public final class NetworkWorldTest {
    /** Set while a guest's client replays the action that opened a menu on the host. */
    public static volatile boolean replaying;

    private static final String SELF = "lazuria/multiplayer/modcode/NetworkWorldTest";

    private NetworkWorldTest() {
    }

    /** The rewritten {@code instanceof}: false for the multiplayer world while a replay runs. */
    public static boolean is(Object value, Class<?> type) {
        return !replaying && type.isInstance(value);
    }

    /** Registers the test's own rewrite. */
    public static void register(AdapterContext context) {
        String world = context.mappings().mapClass("intermediary", "net/minecraft/unmapped/C_34399650");
        register(context, "network-world-test", (name, bytes) -> rewrite(bytes, world), world);
    }

    /**
     * Registers {@code rewrite} over each mod class (jar-mods, ModLoader, Forge 1.2.5 and Fabric mods
     * alike) whose class file, in runtime names, has one of {@code names} in its constant pool (a class, a
     * field or a method name): the classes the rewrite may change. The game's and the loader's own classes
     * keep theirs. A mod archive on disk keeps its own names (a jar-mod's official ones, a 1.2.5 mod's),
     * so the test reads the class as it loads, not the archive.
     */
    public static void register(AdapterContext context, String id, ClassTransform rewrite, String... names) {
        context.transforms().register(id, ClassTransform.Phase.PATCH, 0, ClassTransform.Scope.MOD, null,
                naming(rewrite, names));
    }

    /** {@code rewrite} over a mod class that names one of {@code names}; any other class is left unchanged. */
    public static ClassTransform naming(ClassTransform rewrite, String... names) {
        byte[][] entries = new byte[names.length][];
        for (int i = 0; i < names.length; i++) {
            entries[i] = pool(names[i]);
        }
        return (type, bytes) -> {
            if (type.startsWith("net/minecraft/") || type.startsWith("lazuria/")) {
                return null;
            }
            for (byte[] entry : entries) {
                if (contains(bytes, entry)) {
                    return rewrite.transform(type, bytes);
                }
            }
            return null;
        };
    }

    /** The UTF-8 constant pool entry of a class name: tag 1, its length, then its bytes. */
    private static byte[] pool(String name) {
        byte[] text = name.getBytes(StandardCharsets.UTF_8);
        byte[] out = new byte[text.length + 3];
        out[0] = 1;
        out[1] = (byte) (text.length >> 8);
        out[2] = (byte) text.length;
        System.arraycopy(text, 0, out, 3, text.length);
        return out;
    }

    private static boolean contains(byte[] bytes, byte[] needle) {
        outer:
        for (int i = 0; i + needle.length <= bytes.length; i++) {
            for (int j = 0; j < needle.length; j++) {
                if (bytes[i + j] != needle[j]) {
                    continue outer;
                }
            }
            return true;
        }
        return false;
    }

    /** A mod class with every {@code instanceof} of {@code world} (a runtime internal name) rewritten, else null. */
    public static byte[] rewrite(byte[] bytes, String world) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        if ((node.version & 0xFFFF) < Opcodes.V1_5) {
            return null; // a class constant needs class files of Java 5 or later
        }
        boolean changed = false;
        for (MethodNode method : node.methods) {
            InsnList code = method.instructions;
            for (AbstractInsnNode insn = code.getFirst(); insn != null; insn = insn.getNext()) {
                if (insn.getOpcode() == Opcodes.INSTANCEOF && world.equals(((TypeInsnNode) insn).desc)) {
                    InsnList call = new InsnList();
                    call.add(new LdcInsnNode(Type.getObjectType(world)));
                    call.add(new MethodInsnNode(Opcodes.INVOKESTATIC, SELF, "is",
                            "(Ljava/lang/Object;Ljava/lang/Class;)Z", false));
                    AbstractInsnNode last = call.getLast();
                    code.insertBefore(insn, call);
                    code.remove(insn);
                    insn = last;
                    changed = true;
                }
            }
        }
        if (!changed) {
            return null;
        }
        ClassWriter out = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(out);
        return out.toByteArray();
    }
}
