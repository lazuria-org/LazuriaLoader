package lazuria.mods.patches.railcraft;

import lazuria.api.AdapterContext;
import lazuria.api.Mappings;
import lazuria.mods.patches.InventoryPatch;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/** A loader inserts a copy first and only takes the original when none of the copy came back. */
public final class CartBatchPatch extends InventoryPatch {
    @Override
    public String id() {
        return "mod-patch.cart-batch";
    }

    @Override
    public void configure(AdapterContext context) {
        install(context, StoragePatch.SHA, "railcraft/common/api/InventoryTools", CartBatchPatch::guard);
    }

    public static boolean guard(ClassNode node, Mappings names) {
        String inv = "L" + names.mapClass("intermediary", INVENTORY) + ";";
        String stack = "L" + names.mapClass("intermediary", STACK) + ";";
        for (MethodNode m : node.methods) {
            if (!m.name.equals("moveOneItem") || !m.desc.equals("(" + inv + "I" + inv + "I" + stack + ")Z")) {
                continue;
            }
            String special = null;
            JumpInsnNode exhausted = null;
            for (AbstractInsnNode i : m.instructions.toArray()) {
                if (i.getOpcode() == Opcodes.INSTANCEOF && ((TypeInsnNode) i).desc.endsWith("/ISpecialInventory")) {
                    special = ((TypeInsnNode) i).desc;
                }
                if (i.getOpcode() == Opcodes.IF_ICMPGE && i.getPrevious() instanceof MethodInsnNode) {
                    MethodInsnNode size = (MethodInsnNode) i.getPrevious();
                    if (inv.equals("L" + size.owner + ";") && size.desc.equals("()I")) {
                        exhausted = (JumpInsnNode) i;
                    }
                }
                if (special == null || i.getOpcode() != Opcodes.INVOKESTATIC
                        || !((MethodInsnNode) i).name.equals("moveItemStack")) {
                    continue;
                }
                AbstractInsnNode side = i.getPrevious();
                AbstractInsnNode dest = side.getPrevious();
                AbstractInsnNode batch = dest.getPrevious();
                AbstractInsnNode refused = next(next(next(i)));
                if (exhausted == null || batch.getOpcode() != Opcodes.ALOAD || dest.getOpcode() != Opcodes.ALOAD
                        || side.getOpcode() != Opcodes.ILOAD || refused.getOpcode() != Opcodes.IFNONNULL) {
                    return false;
                }
                // The last rejected stack is still in the local when the loop runs out of slots.
                exhausted.label = ((JumpInsnNode) refused).label;
                // A frame may stand just before the loads. Reuse the original refusal with its empty stack.
                InsnList check = new InsnList();
                check.add(batch.clone(null));
                check.add(dest.clone(null));
                check.add(side.clone(null));
                check.add(new VarInsnNode(Opcodes.ALOAD, ((VarInsnNode) dest).var));
                check.add(new TypeInsnNode(Opcodes.INSTANCEOF, special));
                check.add(new MethodInsnNode(Opcodes.INVOKESTATIC, ERA + "Inventories", "fits",
                        "(" + stack + inv + "IZ)Z", false));
                check.add(new JumpInsnNode(Opcodes.IFEQ, ((JumpInsnNode) refused).label));
                m.instructions.insertBefore(batch, check);
                return true;
            }
        }
        return false;
    }

    private static AbstractInsnNode next(AbstractInsnNode instruction) {
        AbstractInsnNode at = instruction.getNext();
        while (at.getOpcode() < 0) {
            at = at.getNext();
        }
        return at;
    }
}
