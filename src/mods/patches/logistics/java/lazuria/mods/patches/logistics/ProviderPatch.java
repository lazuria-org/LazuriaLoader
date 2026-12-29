package lazuria.mods.patches.logistics;

import lazuria.api.AdapterContext;
import lazuria.api.Mappings;
import lazuria.mods.patches.InventoryChanges;
import lazuria.mods.patches.InventoryPatch;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** A provider splits a stack in place. Only the last item goes through setItem. */
public final class ProviderPatch extends InventoryPatch {
    @Override
    public String id() {
        return "mod-patch.logistics-provider";
    }

    @Override
    public void configure(AdapterContext context) {
        install(context, "f61fc5e2ad079a8821d74754a1479b9123092e7ec88b3ad5aa929feaa010b7777",
                "krapht/InventoryUtil", ProviderPatch::withdraw);
    }

    public static boolean withdraw(ClassNode node, Mappings names) {
        String type = "L" + names.mapClass("intermediary", INVENTORY) + ";";
        for (MethodNode m : node.methods) {
            if (!m.name.equals("getSingleItem")) {
                continue;
            }
            FieldInsnNode stock = null;
            for (AbstractInsnNode i : m.instructions.toArray()) {
                if (i.getOpcode() == Opcodes.GETFIELD && ((FieldInsnNode) i).desc.equals(type)) {
                    stock = (FieldInsnNode) i;
                }
                if (stock != null && i.getOpcode() == Opcodes.ARETURN && i.getPrevious().getOpcode() == Opcodes.ALOAD) {
                    InsnList notice = new InsnList();
                    notice.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    notice.add(stock.clone(null));
                    notice.add(InventoryChanges.notifyInventory(names));
                    m.instructions.insertBefore(i, notice);
                    return true;
                }
            }
        }
        return false;
    }
}
