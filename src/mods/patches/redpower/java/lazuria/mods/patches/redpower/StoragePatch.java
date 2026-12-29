package lazuria.mods.patches.redpower;

import lazuria.api.AdapterContext;
import lazuria.api.Mappings;
import lazuria.mods.patches.InventoryPatch;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

public final class StoragePatch extends InventoryPatch {
    private static final String SHA = "e9873e96bd970ebe7e3e430a1d0bcc21d06fd7d4e1c8906b41d83c7d367bb07d";

    @Override
    public String id() {
        return "mod-patch.redpower-storage";
    }

    @Override
    public void configure(AdapterContext context) {
        install(context, SHA, "eloraam/core/CraftLib",
                (node, names) -> ingredients(node, names, "tool", "addDamageOnCraft", "addDamageContainer"));
        install(context, SHA, "eloraam/core/MachineLib", StoragePatch::transfers);
    }

    public static boolean transfers(ClassNode node, Mappings names) {
        boolean changed = withTags(node, names, "addToInventoryCore");
        String source = names.mapClass("intermediary", INVENTORY);
        String stack = "L" + names.mapClass("intermediary", STACK) + ";";
        for (MethodNode m : node.methods) {
            if (!m.name.equals("collectOneStack") || !m.desc.equals("(L" + source + ";II" + stack + ")" + stack)) {
                continue;
            }
            for (AbstractInsnNode i : m.instructions.toArray()) {
                if (i.getOpcode() != Opcodes.INVOKEINTERFACE) {
                    continue;
                }
                MethodInsnNode call = (MethodInsnNode) i;
                if (source.equals(call.owner) && call.desc.equals("(II)" + stack)
                        && i.getNext().getOpcode() == Opcodes.POP && i.getPrevious().getOpcode() == Opcodes.ILOAD) {
                    AbstractInsnNode read = i.getNext().getNext();
                    while (read.getOpcode() < 0) {
                        read = read.getNext();
                    }
                    if (read.getOpcode() != Opcodes.ALOAD) {
                        return false;
                    }
                    int first = ((VarInsnNode) read).var;
                    int amount = ((VarInsnNode) i.getPrevious()).var;
                    // The first withdrawal supplies the stack. Later ones used to add the requested count.
                    m.instructions.insertBefore(i, new VarInsnNode(Opcodes.ALOAD, first));
                    m.instructions.set(i.getNext(), new VarInsnNode(Opcodes.ISTORE, amount));
                    m.instructions.set(i, new MethodInsnNode(Opcodes.INVOKESTATIC, ERA + "Inventories", "collect",
                            "(L" + source + ";II" + stack + ")I", false));
                    return changed;
                }
            }
        }
        return false;
    }
}
