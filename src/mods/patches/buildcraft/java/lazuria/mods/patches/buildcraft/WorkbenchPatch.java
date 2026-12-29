package lazuria.mods.patches.buildcraft;

import lazuria.api.AdapterContext;
import lazuria.api.Mappings;
import lazuria.mods.patches.InventoryPatch;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

public final class WorkbenchPatch extends InventoryPatch {
    static final String FACTORY = "d0d6d13c971b326e1a77d55feb85a2bf47899b94a0a6fc81e4ab8c0d6ac8bd17";

    @Override
    public String id() {
        return "mod-patch.workbench-supplies";
    }

    @Override
    public void configure(AdapterContext context) {
        install(context, FACTORY, "buildcraft/factory/TileAutoWorkbench", WorkbenchPatch::supplies);
    }

    public static boolean supplies(ClassNode node, Mappings names) {
        String stack = "L" + names.mapClass("intermediary", STACK) + ";";
        String inventory = names.mapClass("intermediary", INVENTORY);
        // The classic table shares the search name but has no two-flag extraction.
        if (node.methods.stream().noneMatch(m -> m.name.equals("extractItem") && m.desc.equals("(ZZ)" + stack))) {
            return false;
        }
        for (MethodNode m : node.methods) {
            if (!m.name.equals("getNearbyItemFromOrientation")) {
                continue;
            }
            MethodInsnNode read = null;
            JumpInsnNode empty = null;
            for (AbstractInsnNode i : m.instructions.toArray()) {
                if (i.getOpcode() == Opcodes.IFNULL && read != null) {
                    empty = (JumpInsnNode) i;
                }
                if (i.getOpcode() != Opcodes.INVOKEINTERFACE || !((MethodInsnNode) i).owner.equals(inventory)) {
                    continue;
                }
                MethodInsnNode call = (MethodInsnNode) i;
                if (call.desc.equals("(I)" + stack) && call.getNext().getOpcode() == Opcodes.ASTORE) {
                    read = call;
                }
                if (empty != null && call.desc.equals("(II)" + stack) && i.getNext().getOpcode() == Opcodes.POP) {
                    int result = ((VarInsnNode) read.getNext()).var;
                    InsnList side = new InsnList();
                    // The direction points out from the table. Its opposite faces the table.
                    side.add(new VarInsnNode(Opcodes.ALOAD, 3));
                    side.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "java/lang/Enum", "ordinal", "()I", false));
                    side.add(new InsnNode(Opcodes.ICONST_1));
                    side.add(new InsnNode(Opcodes.IXOR));
                    m.instructions.insertBefore(read, side);
                    m.instructions.set(read, new MethodInsnNode(Opcodes.INVOKESTATIC, ERA + "Inventories",
                            "exposed", "(L" + inventory + ";II)" + stack, false));
                    // A preview that was refused must never be returned as a refund.
                    InsnList paid = new InsnList();
                    paid.add(new VarInsnNode(Opcodes.ASTORE, result));
                    paid.add(new VarInsnNode(Opcodes.ALOAD, result));
                    paid.add(new JumpInsnNode(Opcodes.IFNULL, empty.label));
                    m.instructions.remove(i.getNext());
                    m.instructions.insert(i, paid);
                    return automatic(node, names, stack, inventory);
                }
            }
        }
        return false;
    }

    private static boolean automatic(ClassNode node, Mappings names, String stack, String inventory) {
        String grid = names.mapClass("intermediary", "net/minecraft/unmapped/C_11727459");
        int checks = 0;
        for (MethodNode m : node.methods) {
            if (!m.name.equals("extractItem") && !m.name.equals("findRecipe")) {
                continue;
            }
            for (AbstractInsnNode i : m.instructions.toArray()) {
                if (i.getOpcode() == Opcodes.INVOKEVIRTUAL && ((MethodInsnNode) i).desc.equals("(L" + grid + ";)" + stack)) {
                    m.instructions.insertBefore(i, new InsnNode(Opcodes.DUP_X1));
                    m.instructions.insert(i, new MethodInsnNode(Opcodes.INVOKESTATIC, ERA + "machines/HandCrafting",
                            "automatic", "(L" + inventory + ";" + stack + ")" + stack, false));
                    checks++;
                }
            }
        }
        return checks == 2;
    }
}
