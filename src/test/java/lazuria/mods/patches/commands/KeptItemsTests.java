package lazuria.mods.patches.commands;

import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

public final class KeptItemsTests {
    private KeptItemsTests() {
    }

    /** The death fills the guest's own bag, and the mod's code for a new player finds none: the host gives it back. */
    public static void testADeathFillsTheGuestsBagAndTheHostEmptiesIt() {
        check(asked("dc", "die"), "filled ");
        check(asked("PlayerHelper", "setup"), "emptied ");
        ClassNode node = type("PlayerHelper");
        MethodVisitor m = node.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        m.visitFieldInsn(Opcodes.GETSTATIC, "PlayerHelper", "INV_BEFORE_DEATH", "Lix;");
        m.visitFieldInsn(Opcodes.PUTSTATIC, "PlayerHelper", "INV_BEFORE_DEATH", "Lix;");
        m.visitInsn(Opcodes.RETURN);
        check(asked(node), "emptied put ");
    }

    private static ClassNode type(String name) {
        ClassNode node = new ClassNode();
        node.visit(Opcodes.V1_5, Opcodes.ACC_PUBLIC, name, null, "java/lang/Object", null);
        node.visitField(Opcodes.ACC_PUBLIC, "ep", "Ldc;", null, null);
        return node;
    }

    private static String asked(String name, String method) {
        ClassNode node = type(name);
        MethodVisitor m = node.visitMethod(Opcodes.ACC_PUBLIC, method, "()V", null, null);
        m.visitFieldInsn(Opcodes.GETSTATIC, "PlayerHelper", "INV_BEFORE_DEATH", "Lix;");
        m.visitInsn(Opcodes.POP);
        m.visitInsn(Opcodes.RETURN);
        return asked(node);
    }

    private static String asked(ClassNode node) {
        KeptItemsPatch.separate(node);
        StringBuilder out = new StringBuilder();
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (insn instanceof MethodInsnNode) {
                    out.append(((MethodInsnNode) insn).name).append(' ');
                }
            }
        }
        return out.toString();
    }

    private static void check(String is, String wanted) {
        if (!is.equals(wanted)) {
            throw new AssertionError(is + "instead of " + wanted);
        }
    }
}
