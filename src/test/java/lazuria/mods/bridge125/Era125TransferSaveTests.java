package lazuria.mods.bridge125;

import lazuria.api.Mappings;
import lazuria.mods.patches.InventoryChanges;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

public final class Era125TransferSaveTests {
    private Era125TransferSaveTests() {
    }

    public static void testOnlyACompletedTransferMarksTheDestination() throws Exception {
        ClassNode node = new ClassNode();
        MethodNode move = new MethodNode();
        node.methods.add(move);
        move.name = "move";
        move.desc = "(Llw;)V";
        Mappings names = Bridge125Tests.mappings("clientOfficial");
        move.instructions.add(new InsnNode(Opcodes.IADD));
        move.instructions.add(new FieldInsnNode(Opcodes.PUTFIELD, "iz", "a", "I"));
        if (InventoryChanges.transfer(node, names, move.name, move.desc)) {
            throw new AssertionError("not a transfer yet");
        }
        move.instructions.add(new InsnNode(Opcodes.ISUB));
        move.instructions.add(new FieldInsnNode(Opcodes.PUTFIELD, "iz", "a", "I"));
        if (!InventoryChanges.transfer(node, names, move.name, move.desc)) {
            throw new AssertionError("missed debit");
        }
        MethodInsnNode notice = (MethodInsnNode) move.instructions.getLast();
        if (notice.getOpcode() != Opcodes.INVOKEINTERFACE || !notice.owner.equals("lw")
                || !notice.name.equals("y_") || !notice.desc.equals("()V")) {
            throw new AssertionError("did not notify the inventory");
        }
    }
}
