package lazuria.mods.patches.additional;

import lazuria.api.AdapterContext;
import lazuria.api.Mappings;
import lazuria.mods.patches.InventoryPatch;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

public final class CompactorPatch extends InventoryPatch {
    @Override
    public String id() {
        return "mod-patch.compactor";
    }

    @Override
    public void configure(AdapterContext context) {
        install(context, "5fdecfab27c301eaace18cafb5dd1bea65c7552e8182fe0b7f415261674d77bf",
                "AdditionalBuildcraftObjects/PipeItemsCompactor", CompactorPatch::compact);
    }

    public static boolean compact(ClassNode node, Mappings names) {
        String stack = names.mapClass("intermediary", STACK);
        for (MethodNode m : node.methods) {
            if (!m.name.equals("entityEntered")) {
                continue;
            }
            for (AbstractInsnNode i : m.instructions.toArray()) {
                if (i.getOpcode() == Opcodes.BIPUSH && ((IntInsnNode) i).operand == 16
                        && i.getPrevious().getOpcode() == Opcodes.GETFIELD
                        && stack.equals(((FieldInsnNode) i.getPrevious()).owner)
                        && i.getNext().getOpcode() == Opcodes.IF_ICMPGE) {
                    // Use the existing pass-through for stacks the counter cannot represent.
                    JumpInsnNode skip = (JumpInsnNode) i.getNext();
                    m.instructions.remove(i.getPrevious());
                    m.instructions.set(i, new MethodInsnNode(Opcodes.INVOKESTATIC, ERA + "ItemStacks",
                            "compactable", "(L" + stack + ";)Z", false));
                    m.instructions.set(skip, new JumpInsnNode(Opcodes.IFEQ, skip.label));
                    return true;
                }
            }
        }
        return false;
    }
}
