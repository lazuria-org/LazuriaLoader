package lazuli.loader.adapter.host;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.TreeSet;
import lazuli.loader.spi.AdapterContext;
import lazuli.loader.spi.Archive;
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

    private static final String SELF = "lazuli/loader/adapter/host/NetworkWorldTest";

    private NetworkWorldTest() {
    }

    /** The rewritten {@code instanceof}: false for the multiplayer world while a replay runs. */
    public static boolean is(Object value, Class<?> type) {
        return !replaying && type.isInstance(value);
    }

    /**
     * The mods' classes, jar-mods included, whose constant pool names {@code world}: the classes the
     * rewrite may change. The game's own classes keep their test.
     */
    static Set<String> targets(AdapterContext context, String world) {
        byte[] entry = pool(world);
        Set<String> out = new TreeSet<>();
        for (Archive archive : context.archives()) {
            for (String name : archive.entries()) {
                if (!name.endsWith(".class") || name.startsWith("net/minecraft/") || name.startsWith("lazuli/")) {
                    continue;
                }
                String type = name.substring(0, name.length() - 6);
                if (!context.mappings().unmapClass("intermediary", type).equals(type)) {
                    continue;
                }
                try {
                    if (contains(archive.read(name), entry)) {
                        out.add(type);
                    }
                } catch (IOException e) {
                    // an unreadable entry is no target
                }
            }
        }
        return out;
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
    static byte[] rewrite(byte[] bytes, String world) {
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
