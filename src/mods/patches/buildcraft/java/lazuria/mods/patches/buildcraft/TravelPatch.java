package lazuria.mods.patches.buildcraft;

import lazuria.api.AdapterContext;
import lazuria.api.Mappings;
import lazuria.mods.patches.InventoryPatch;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** A crowded or broken pipe groups its travelling stacks before any receiving inventory sees them. */
public final class TravelPatch extends InventoryPatch {
    @Override
    public String id() {
        return "mod-patch.pipe-travel";
    }

    @Override
    public void configure(AdapterContext context) {
        install(context, "215e5db27347227055e30545925c359026c3a75646d322994ebbe12e05bfba50",
                "buildcraft/transport/PipeTransportItems", TravelPatch::group);
    }

    public static boolean group(ClassNode node, Mappings names) {
        String stack = names.mapClass("intermediary", STACK);
        String id = names.mapField("intermediary", STACK, "f_59294634", "I");
        for (MethodNode m : node.methods) {
            if (!m.name.equals("groupEntities")) {
                continue;
            }
            FieldInsnNode first = null;
            for (AbstractInsnNode i : m.instructions.toArray()) {
                if (i.getOpcode() != Opcodes.GETFIELD || !((FieldInsnNode) i).owner.equals(stack)
                        || !((FieldInsnNode) i).name.equals(id)) {
                    continue;
                }
                if (first == null) {
                    first = (FieldInsnNode) i;
                } else if (i.getNext().getOpcode() == Opcodes.IF_ICMPNE) {
                    JumpInsnNode different = (JumpInsnNode) i.getNext();
                    m.instructions.remove(first);
                    m.instructions.set(i, new MethodInsnNode(Opcodes.INVOKESTATIC, ERA + "ItemStacks",
                            "mergeable", "(L" + stack + ";L" + stack + ";)Z", false));
                    m.instructions.set(different, new JumpInsnNode(Opcodes.IFEQ, different.label));
                    return true;
                }
            }
        }
        return false;
    }
}
