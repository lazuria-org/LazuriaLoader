package lazuria.mods.bridge125;

import java.lang.reflect.Method;
import java.util.Collections;
import lazuria.api.Mappings;
import lazuria.mods.patches.InventoryPatch;
import lazuria.mods.patches.buildcraft.PipeStoragePatch;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;

/** The item, damage and count of two stacks need not distinguish them. */
public final class Era125TransferTests {
    private Era125TransferTests() {
    }

    public static void testTwoDroneTagsAtTheSamePipe() throws Exception {
        Mappings names = Bridge125Tests.mappings("clientOfficial");
        ClassNode pipe = fixture();
        if (!PipeStoragePatch.compareItems(pipe, names) || !InventoryPatch.withTags(pipe, names, "store")) {
            throw new AssertionError("the two forms of comparison");
        }
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        pipe.accept(writer);
        ClassLoader game = Bridge125Tests.client(Collections.singletonMap("Feed.class", writer.toByteArray()));
        Bridge125Tests.Game beta = new Bridge125Tests.Game(Bridge125Tests.mappings("clientOfficial"), game);
        beta.staticField("C_81592558", "f_44428008");
        Class<?> feed = game.loadClass("Feed");
        Method add = feed.getMethod("tryAdding", game.loadClass("lw"), int.class, boolean.class, boolean.class);
        Method store = feed.getMethod("store", game.loadClass("iz"), game.loadClass("iz"));
        Method put = beta.method("C_74087615", "m_20318863", "(Ljava/lang/String;I)V");
        Object a = beta.stack(1, 5);
        Object b = beta.stack(1, 1);
        Object[] slots = new Object[9];
        slots[0] = a;
        slots[1] = b;
        Object grid = beta.grid(slots);
        Object left = beta.type("C_74087615").getConstructor().newInstance();
        Object right = left.getClass().getConstructor().newInstance();
        put.invoke(left, "genes", 2);
        a.getClass().getField("lazuria$tag").set(a, left);
        b.getClass().getField("lazuria$tag").set(b, right);
        for (int strain : new int[] {1, 2}) {
            put.invoke(right, "genes", strain);
            if ((Boolean) add.invoke(null, grid, 0, false, false) != (strain == 2)
                    || (Boolean) store.invoke(null, a, b) != (strain == 2)) {
                throw new AssertionError("wrong merge for strain " + strain);
            }
        }
        b = b.getClass().getConstructor(int.class, int.class, int.class).newInstance(1, 1, 3);
        b.getClass().getField("lazuria$tag").set(b, right);
        if ((Boolean) store.invoke(null, a, b)) {
            throw new AssertionError("different damage");
        }
    }

    private static ClassNode fixture() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC, "Feed", null, "java/lang/Object", null);
        int flags = Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC;
        MethodVisitor m = writer.visitMethod(flags, "tryAdding", "(Llw;IZZ)Z", null, null);
        m.visitCode();
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitMethodInsn(Opcodes.INVOKEINTERFACE, "lw", "d", "()I", true);
        m.visitInsn(Opcodes.POP);
        for (int slot = 0; slot < 2; slot++) {
            m.visitVarInsn(Opcodes.ALOAD, 0);
            m.visitInsn(Opcodes.ICONST_0 + slot);
            m.visitMethodInsn(Opcodes.INVOKEINTERFACE, "lw", "f_", "(I)Liz;", true);
            m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "iz", "a", "()Lgm;", false);
        }
        Label other = new Label();
        m.visitJumpInsn(Opcodes.IF_ACMPNE, other);
        m.visitInsn(Opcodes.ICONST_1);
        m.visitInsn(Opcodes.IRETURN);
        m.visitLabel(other);
        m.visitInsn(Opcodes.ICONST_0);
        m.visitInsn(Opcodes.IRETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();
        m = writer.visitMethod(flags, "store", "(Liz;Liz;)Z", null, null);
        m.visitCode();
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitVarInsn(Opcodes.ALOAD, 1);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "iz", "a", "(Liz;)Z", false);
        m.visitInsn(Opcodes.IRETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();
        writer.visitEnd();
        return Bridge125Tests.fullNode(writer.toByteArray());
    }
}
