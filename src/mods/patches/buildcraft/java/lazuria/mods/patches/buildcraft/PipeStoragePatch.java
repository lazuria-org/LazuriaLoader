package lazuria.mods.patches.buildcraft;

import lazuria.api.AdapterContext;
import lazuria.api.Mappings;
import lazuria.mods.patches.InventoryChanges;
import lazuria.mods.patches.InventoryPatch;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** This pipe compares item objects before damage. Keep both stacks until their tags have been compared. */
public final class PipeStoragePatch extends InventoryPatch {
    @Override
    public String id() {
        return "mod-patch.pipe-storage";
    }

    @Override
    public void configure(AdapterContext context) {
        install(context, "37baebd2a66fa06c387401dc2582975ddc9bce02d1a6688d21988e346f164e9c",
                "buildcraft/core/StackUtil", PipeStoragePatch::receive);
    }

    public static boolean receive(ClassNode node, Mappings names) {
        String inventory = names.mapClass("intermediary", INVENTORY);
        return compareItems(node, names)
                && InventoryChanges.transfer(node, names, "tryAdding", "(L" + inventory + ";IZZ)Z");
    }

    public static boolean compareItems(ClassNode node, Mappings names) {
        String stack = names.mapClass("intermediary", STACK);
        String item = names.mapDescriptor("intermediary", "()Lnet/minecraft/unmapped/C_98888256;");
        for (MethodNode method : node.methods) {
            if (!method.name.equals("tryAdding") || !method.desc.endsWith(";IZZ)Z")) {
                continue;
            }
            // The classic pipe has the same name and signature but never checks the inventory limit.
            MethodInsnNode first = null;
            MethodInsnNode second = null;
            boolean limit = false;
            for (AbstractInsnNode i : method.instructions) {
                if (i.getOpcode() == Opcodes.INVOKEINTERFACE && ((MethodInsnNode) i).desc.equals("()I")) {
                    limit = true;
                }
                if (i.getOpcode() == Opcodes.INVOKEVIRTUAL && ((MethodInsnNode) i).owner.equals(stack)
                        && ((MethodInsnNode) i).desc.equals(item)) {
                    if (first == null) {
                        first = (MethodInsnNode) i;
                    } else {
                        second = (MethodInsnNode) i;
                    }
                }
            }
            if (limit && second != null && second.getNext().getOpcode() == Opcodes.IF_ACMPNE) {
                JumpInsnNode branch = (JumpInsnNode) second.getNext();
                method.instructions.remove(first);
                method.instructions.set(second, new MethodInsnNode(Opcodes.INVOKESTATIC, ERA + "ItemStacks",
                        "mergeable", "(L" + stack + ";L" + stack + ";)Z", false));
                method.instructions.set(branch, new JumpInsnNode(Opcodes.IFEQ, branch.label));
                return true;
            }
        }
        return false;
    }
}
