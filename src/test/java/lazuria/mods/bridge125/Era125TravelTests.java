package lazuria.mods.bridge125;

import lazuria.mods.patches.buildcraft.TravelPatch;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

public final class Era125TravelTests {
    private Era125TravelTests() {
    }

    public static void testGroupingKeepsTheStacksUntilTheirTagsHaveBeenCompared() throws Exception {
        ClassNode node = new ClassNode();
        MethodNode m = new MethodNode();
        m.name = "groupEntities";
        node.methods.add(m);
        for (int i = 1; i <= 2; i++) {
            m.instructions.add(new VarInsnNode(Opcodes.ALOAD, i));
            m.instructions.add(new FieldInsnNode(Opcodes.GETFIELD, "iz", "c", "I"));
        }
        LabelNode separate = new LabelNode();
        m.instructions.add(new JumpInsnNode(Opcodes.IF_ICMPNE, separate));
        if (!TravelPatch.group(node, Bridge125Tests.mappings("clientOfficial")) || m.instructions.size() != 4
                || !((MethodInsnNode) m.instructions.get(2)).name.equals("mergeable")
                || m.instructions.getLast().getOpcode() != Opcodes.IFEQ
                || ((JumpInsnNode) m.instructions.getLast()).label != separate) {
            throw new AssertionError("a different tag must skip the merge");
        }
    }
}
