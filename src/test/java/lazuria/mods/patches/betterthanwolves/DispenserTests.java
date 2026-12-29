package lazuria.mods.patches.betterthanwolves;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LookupSwitchInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

public final class DispenserTests implements Opcodes {
    private DispenserTests() {
    }

    public static void testAConvertedCartAndItsTrackStayPut() {
        ClassNode node = new ClassNode();
        MethodNode m = new MethodNode();
        m.name = "ConsumeEntityAtTargetLoc";
        node.methods.add(m);
        m.instructions.add(new VarInsnNode(ALOAD, 12));
        m.instructions.add(new FieldInsnNode(GETFIELD, "Cart", "type", "I"));
        m.instructions.add(new VarInsnNode(ISTORE, 13));
        VarInsnNode remove = new VarInsnNode(ALOAD, 12);
        m.instructions.add(remove);
        m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, "Cart", "remove", "()V", false));
        m.instructions.add(new VarInsnNode(ILOAD, 13));
        LabelNode plain = new LabelNode();
        LabelNode handled = new LabelNode();
        m.instructions.add(new LookupSwitchInsnNode(plain, new int[] {0}, new LabelNode[] {plain}));
        m.instructions.add(plain);
        m.instructions.add(new JumpInsnNode(GOTO, handled));
        m.instructions.add(handled);
        if (!DispenserPatch.leaveCart(node) || remove.getPrevious().getOpcode() != IFNE
                || ((JumpInsnNode) remove.getPrevious()).label != handled
                || !((MethodInsnNode) remove.getPrevious().getPrevious()).name.equals("translated")) {
            throw new AssertionError("the bridge cart must skip removal and the plain cart conversion");
        }
    }
}
