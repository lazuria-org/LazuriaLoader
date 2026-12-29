package lazuria.mods.patches.creeps;

import java.lang.reflect.Proxy;
import lazuria.api.Mappings;
import org.objectweb.asm.Label;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

public final class MountKeyTests implements Opcodes {
    private MountKeyTests() {
    }

    public static void testTypingASpaceTakesTheSamePathAsJumpReleased() {
        check("org/lwjgl/input/Keyboard", "isKeyDown", "(I)Z");
        check("lazuria/multiplayer/game/modcode/GuestInput", "keyDown", "(I)Z");
        check("lazuria/multiplayer/game/modcode/GuestInput", "riderKey", "(ILjava/lang/Object;)Z");
    }

    private static void check(String owner, String key, String desc) {
        ClassNode n = new ClassNode();
        MethodNode m = new MethodNode(ACC_PUBLIC, "ride", "()V", null, null);
        n.methods.add(m);
        m.visitVarInsn(ALOAD, 0);
        m.visitFieldInsn(GETFIELD, "Mount", "passenger", "Ljava/lang/Object;");
        m.visitInsn(POP);
        m.visitIntInsn(BIPUSH, 57);
        if (key.equals("riderKey")) {
            m.visitVarInsn(ALOAD, 0);
            m.visitFieldInsn(GETFIELD, "Mount", "passenger", "Ljava/lang/Object;");
        }
        m.visitMethodInsn(INVOKESTATIC, owner, key, desc, false);
        Label rest = new Label();
        m.visitJumpInsn(IFEQ, rest);
        JumpInsnNode released = (JumpInsnNode) m.instructions.getLast();
        m.visitInsn(RETURN);
        m.visitLabel(rest);
        m.visitInsn(RETURN);
        Mappings names = (Mappings) Proxy.newProxyInstance(MountKeyTests.class.getClassLoader(),
                new Class<?>[] {Mappings.class}, (p, method, a) -> "passenger");
        if (!MountKeyPatch.jump(n, names)) {
            throw new AssertionError("missing rider key");
        }
        AbstractInsnNode test = released.getNext().getNext();
        if (released.getNext().getOpcode() != ACONST_NULL || !((MethodInsnNode) test).name.equals("isGUIOpen")
                || test.getNext().getOpcode() != IFEQ || ((JumpInsnNode) test.getNext()).label != released.label) {
            throw new AssertionError("typing lifted the mount");
        }
    }
}
