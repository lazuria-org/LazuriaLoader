package lazuli.loader.adapter.bridge125;

import java.util.HashMap;
import java.util.Map;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/** A private game member a translated 1.2.5 class reaches is made public; others keep Beta's access. */
public final class Era125ReachTests {
    private Era125ReachTests() {
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    /** The tainted creeper calls its game parent's private fuse direction through its own class. */
    public static void testAPrivateMemberAModReachesIsOpened() throws Exception {
        Map<String, byte[]> game = new HashMap<>();
        game.put("gb", type("gb", "java/lang/Object", null));
        Map<String, byte[]> mine = new HashMap<>();
        mine.put("thaum/Creeper", type("thaum/Creeper", "gb", "thaum/Creeper"));
        Map<String, java.util.Set<String>> open = PrivateReach.find(mine, game::get);
        check(open.toString().equals("{gb=[v ()I]}"), open.toString());
        ClassNode node = new ClassNode();
        new ClassReader(new PrivateReach(open).transform("gb", game.get("gb"))).accept(node, 0);
        for (MethodNode m : node.methods) {
            if (m.name.equals("v")) {
                check((m.access & Opcodes.ACC_PUBLIC) != 0 && (m.access & Opcodes.ACC_PRIVATE) == 0, "opened");
            }
            if (m.name.equals("w")) {
                check((m.access & Opcodes.ACC_PRIVATE) != 0, "a member no mod reaches keeps Beta's access");
            }
        }
        check(PrivateReach.find(new HashMap<>(), game::get).isEmpty(), "no 1.2.5 class, nothing opened");
    }

    /** A class with private v() and w(); with {@code calls}, a method calling {@code calls.v()}. */
    private static byte[] type(String name, String parent, String calls) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC, name, null, parent, null);
        for (String m : calls == null ? new String[] {"v", "w"} : new String[] {"tick"}) {
            MethodVisitor v = writer.visitMethod(calls == null ? Opcodes.ACC_PRIVATE : Opcodes.ACC_PUBLIC, m,
                    calls == null ? "()I" : "()V", null, null);
            v.visitCode();
            if (calls == null) {
                v.visitInsn(Opcodes.ICONST_0);
                v.visitInsn(Opcodes.IRETURN);
            } else {
                v.visitVarInsn(Opcodes.ALOAD, 0);
                v.visitMethodInsn(Opcodes.INVOKEVIRTUAL, calls, "v", "()I", false);
                v.visitInsn(Opcodes.POP);
                v.visitInsn(Opcodes.RETURN);
            }
            v.visitMaxs(0, 0);
            v.visitEnd();
        }
        writer.visitEnd();
        return writer.toByteArray();
    }
}
