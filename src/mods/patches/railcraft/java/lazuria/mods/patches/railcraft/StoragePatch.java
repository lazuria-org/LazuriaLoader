package lazuria.mods.patches.railcraft;

import lazuria.api.AdapterContext;
import lazuria.api.Mappings;
import lazuria.mods.patches.InventoryChanges;
import lazuria.mods.patches.InventoryPatch;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

public final class StoragePatch extends InventoryPatch {
    static final String SHA = "994bda2ca960fd931482b47858a74a46ebd3fef7684c1213ed1a52846c8f56b6";

    @Override
    public String id() {
        return "mod-patch.railcraft-storage";
    }

    @Override
    public void configure(AdapterContext context) {
        install(context, SHA, "railcraft/common/carts/ItemCart", StoragePatch::carts);
        install(context, SHA, "railcraft/common/api/InventoryTools", StoragePatch::receive);
    }

    public static boolean receive(ClassNode node, Mappings names) {
        String stack = "L" + names.mapClass("intermediary", STACK) + ";";
        String inventory = names.mapClass("intermediary", INVENTORY);
        return withTags(node, names, "isRoomForStack", "moveItemStack")
                && InventoryChanges.transfer(node, names, "moveItemStack", "(" + stack + "L" + inventory + ";)" + stack);
    }

    public static boolean carts(ClassNode node, Mappings names) {
        for (MethodNode m : node.methods) {
            if (m.name.equals("<init>") && m.desc.startsWith("(IL") && m.desc.endsWith("/EnumCart;)V")) {
                for (AbstractInsnNode i : m.instructions) {
                    if (i.getOpcode() == Opcodes.RETURN) {
                        InsnList remember = new InsnList();
                        remember.add(new VarInsnNode(Opcodes.ALOAD, 0));
                        remember.add(new VarInsnNode(Opcodes.ALOAD, 2));
                        remember.add(new MethodInsnNode(Opcodes.INVOKESTATIC, ERA + "machines/HandCrafting", "cart",
                                "(L" + names.mapClass("intermediary", ITEM) + ";Ljava/lang/Enum;)V", false));
                        m.instructions.insertBefore(i, remember);
                        return true;
                    }
                }
            }
        }
        return false;
    }
}
