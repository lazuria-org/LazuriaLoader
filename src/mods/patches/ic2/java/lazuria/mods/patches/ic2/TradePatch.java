package lazuria.mods.patches.ic2;

import lazuria.api.AdapterContext;
import lazuria.api.Mappings;
import lazuria.mods.patches.InventoryPatch;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/** IC2 1.97 counts stock before taking payment. Its quote, withdrawal and deposit must agree. */
public final class TradePatch extends InventoryPatch {
    private static final String SHA = "87dc6daa69b0594512db09bb736e8eaf7a6d9c0df1d264c97bca6ba01180a98a";

    @Override
    public String id() {
        return "mod-patch.ic2-trade";
    }

    @Override
    public void configure(AdapterContext context) {
        install(context, SHA, "ic2/common/TileEntityTradeOMat", TradePatch::trade);
        install(context, SHA, "ic2/common/StackUtil", TradePatch::store);
    }

    public static boolean trade(ClassNode node, Mappings names) {
        int copies = 0;
        int limits = 0;
        for (MethodNode m : node.methods) {
            if (!m.desc.equals("()V")) {
                continue;
            }
            int inventory = -1;
            for (AbstractInsnNode i : m.instructions.toArray()) {
                if (i.getOpcode() == Opcodes.CHECKCAST
                        && ((TypeInsnNode) i).desc.equals(names.mapClass("intermediary", INVENTORY))
                        && i.getNext().getOpcode() == Opcodes.ASTORE) {
                    inventory = ((VarInsnNode) i.getNext()).var;
                }
                if (!(i instanceof MethodInsnNode)) {
                    continue;
                }
                MethodInsnNode call = (MethodInsnNode) i;
                tags(m, call, names);
                if (inventory < 0 || m.name.equals("updateStock")) {
                    continue;
                }
                // Only the two capacity sums concern the neighbour. The output has its own limit.
                if (maximum(call, names) && (next(i).getOpcode() == Opcodes.IADD
                        || next(i).getOpcode() == Opcodes.ALOAD && next(next(i)).getOpcode() == Opcodes.GETFIELD
                        && next(next(next(i))).getOpcode() == Opcodes.ISUB)) {
                    limit(m, call, names, inventory);
                    limits++;
                }
                if (copy(m, call, names)) {
                    copies++;
                }
            }
        }
        return copies == 2 && limits == 2;
    }

    public static boolean store(ClassNode node, Mappings names) {
        int limits = 0;
        int copies = 0;
        for (MethodNode m : node.methods) {
            boolean put = m.name.equals("putInInventory");
            if (!put && !m.name.equals("getFromInventory")) {
                continue;
            }
            for (AbstractInsnNode i : m.instructions.toArray()) {
                if (!(i instanceof MethodInsnNode)) {
                    continue;
                }
                MethodInsnNode call = (MethodInsnNode) i;
                tags(m, call, names);
                if (put && maximum(call, names)) {
                    // An old overfull slot has no space. A negative transfer would grow the payment.
                    AbstractInsnNode end = next(call);
                    if (end.getOpcode() == Opcodes.ALOAD && next(next(end)).getOpcode() == Opcodes.ISUB) {
                        InsnList clamp = new InsnList();
                        clamp.add(new InsnNode(Opcodes.ICONST_0));
                        clamp.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "java/lang/Math", "max", "(II)I", false));
                        m.instructions.insert(next(next(end)), clamp);
                    }
                    limit(m, call, names, 0);
                    limits++;
                }
                if (put && copy(m, call, names)) {
                    copies++;
                }
            }
        }
        return limits == 2 && copies == 1 && compare(node, names, "putInInventory");
    }

    private static boolean maximum(MethodInsnNode call, Mappings names) {
        return call.owner.equals(names.mapClass("intermediary", STACK)) && call.desc.equals("()I")
                && call.name.equals(names.mapMethod("intermediary", STACK, "m_02549920", "()I"));
    }

    private static void limit(MethodNode m, MethodInsnNode call, Mappings names, int inventory) {
        m.instructions.insertBefore(call, new VarInsnNode(Opcodes.ALOAD, inventory));
        m.instructions.set(call, new MethodInsnNode(Opcodes.INVOKESTATIC, ERA + "Inventories", "limit",
                names.mapDescriptor("intermediary", "(L" + STACK + ";L" + INVENTORY + ";)I"), false));
    }

    /** Keep IC2's own test for worn tools. Tags distinguish even otherwise identical payments. */
    private static void tags(MethodNode m, MethodInsnNode call, Mappings names) {
        String type = names.mapDescriptor("intermediary", "L" + STACK + ";");
        if (!call.name.equals("isStackEqual") || !call.desc.equals("(" + type + type + ")Z")) {
            return;
        }
        m.instructions.insertBefore(call, new InsnNode(Opcodes.DUP2));
        InsnList guard = new InsnList();
        guard.add(new InsnNode(Opcodes.DUP_X2));
        guard.add(new InsnNode(Opcodes.POP));
        guard.add(new MethodInsnNode(Opcodes.INVOKESTATIC, ERA + "ItemStacks", "andTags",
                "(Z" + type + type + ")Z", false));
        m.instructions.insert(call, guard);
    }

    /** The stack whose damage was read is also the source of the tag. */
    private static boolean copy(MethodNode m, MethodInsnNode call, Mappings names) {
        if (!call.name.equals("<init>") || !call.desc.equals("(III)V")
                || !call.owner.equals(names.mapClass("intermediary", STACK))) {
            return false;
        }
        AbstractInsnNode damage = call.getPrevious();
        if (damage.getOpcode() != Opcodes.INVOKEVIRTUAL || !((MethodInsnNode) damage).owner.equals(call.owner)) {
            return false;
        }
        int source = m.maxLocals++;
        InsnList remember = new InsnList();
        remember.add(new InsnNode(Opcodes.DUP));
        remember.add(new VarInsnNode(Opcodes.ASTORE, source));
        m.instructions.insertBefore(damage, remember);
        InsnList tag = new InsnList();
        tag.add(new VarInsnNode(Opcodes.ALOAD, source));
        String type = "L" + call.owner + ";";
        tag.add(new MethodInsnNode(Opcodes.INVOKESTATIC, ERA + "ItemStacks", "copied",
                "(" + type + type + ")" + type, false));
        m.instructions.insert(call, tag);
        return true;
    }

    private static AbstractInsnNode next(AbstractInsnNode i) {
        do {
            i = i.getNext();
        } while (i.getOpcode() < 0);
        return i;
    }
}
