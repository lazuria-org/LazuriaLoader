package lazuria.mods.patches;

import lazuria.api.Mappings;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** Changing the two counts in place bypasses the inventory's setter and its save notification. */
public final class InventoryChanges {
    private InventoryChanges() {
    }

    public static boolean transfer(ClassNode node, Mappings names, String operation, String descriptor) {
        String stack = names.mapClass("intermediary", InventoryPatch.STACK);
        String count = names.mapField("intermediary", InventoryPatch.STACK, "f_60602012", "I");
        for (MethodNode m : node.methods) {
            if (!m.name.equals(operation) || !m.desc.equals(descriptor)) {
                continue;
            }
            boolean credit = false;
            for (AbstractInsnNode i : m.instructions.toArray()) {
                if (i.getOpcode() == Opcodes.PUTFIELD && ((FieldInsnNode) i).owner.equals(stack)
                        && ((FieldInsnNode) i).name.equals(count)) {
                    if (credit && i.getPrevious().getOpcode() == Opcodes.ISUB) {
                        InsnList notice = new InsnList();
                        notice.add(new VarInsnNode(Opcodes.ALOAD, 1));
                        notice.add(notifyInventory(names));
                        m.instructions.insert(i, notice);
                        return true;
                    }
                    credit = i.getPrevious().getOpcode() == Opcodes.IADD;
                }
            }
        }
        return false;
    }

    public static MethodInsnNode notifyInventory(Mappings names) {
        String type = InventoryPatch.INVENTORY;
        String dirty = names.mapMethod("intermediary", type, "m_38999452", "()V");
        return new MethodInsnNode(Opcodes.INVOKEINTERFACE, names.mapClass("intermediary", type), dirty, "()V", true);
    }
}
