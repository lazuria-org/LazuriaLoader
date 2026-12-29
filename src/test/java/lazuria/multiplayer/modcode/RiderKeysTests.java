package lazuria.multiplayer.modcode;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

public final class RiderKeysTests implements Opcodes {
    public static void testAMountAsksItsRiderInsteadOfTheHost() {
        ClassWriter out = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        out.visit(V1_8, ACC_PUBLIC, "Mount", null, "Entity", null);
        for (String name : new String[] {"rider", "target"}) {
            MethodVisitor m = out.visitMethod(ACC_PUBLIC, name, "()Z", null, null);
            m.visitCode();
            m.visitVarInsn(ALOAD, 0);
            m.visitFieldInsn(GETFIELD, "Mount", name, "LEntity;");
            m.visitInsn(POP);
            m.visitIntInsn(BIPUSH, 42);
            m.visitMethodInsn(INVOKESTATIC, "org/lwjgl/input/Keyboard", "isKeyDown", "(I)Z", false);
            m.visitInsn(IRETURN);
            m.visitMaxs(0, 0);
            m.visitEnd();
        }
        out.visitEnd();
        ClassNode result = new ClassNode();
        new ClassReader(PlayerTicks.rewrite(out.toByteArray(), false, "rider", "LEntity;")).accept(result, 0);
        for (int n = 0; n < 2; n++) {
            AbstractInsnNode call = result.methods.get(n).instructions.getLast().getPrevious();
            if (!((MethodInsnNode) call).name.equals(n == 0 ? "riderKey" : "keyDown")) {
                throw new AssertionError("wrong keyboard");
            }
        }
    }
}
