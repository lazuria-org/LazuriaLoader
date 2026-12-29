package lazuria.mods.patches.exchange;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

public final class EquipmentTests implements Opcodes {
    private EquipmentTests() {
    }

    public static void testEquipmentPassIncludesRepairAndLeavesInputAlone() {
        ClassNode node = new ClassNode();
        node.name = "mod_EE";
        MethodNode equipment = new MethodNode(ACC_STATIC, "doEquipmentResetCheck", "()V", null, null);
        equipment.visitInsn(RETURN);
        MethodNode tick = new MethodNode(1, "OnTickInGame", "(LGame;)Z", null, null);
        tick.visitMethodInsn(INVOKESTATIC, node.name, equipment.name, "()V", false);
        tick.visitMethodInsn(INVOKESTATIC, node.name, "input", "()V", false);
        tick.visitFieldInsn(GETSTATIC, node.name, "regenArmorCounter", "I");
        tick.visitInsn(POP);
        tick.visitInsn(ICONST_1);
        tick.visitInsn(IRETURN);
        node.methods.add(tick);
        node.methods.add(equipment);
        if (!EquipmentPatch.repair(node) || node.methods.size() != 3
                || !((MethodInsnNode) equipment.instructions.get(2)).name.equals(node.methods.get(2).name)
                || node.methods.get(2).instructions.getFirst().getOpcode() != GETSTATIC
                || !((MethodInsnNode) tick.instructions.get(1)).name.equals("input")
                || !EquipmentPatch.personal("ItemSoulStone", "tickCount")
                || !EquipmentPatch.personal("ItemDarkAxe", "chargeLevel")
                || EquipmentPatch.personal("mod_EE", "renderID")) {
            throw new AssertionError("the equipment and input passes were mixed");
        }
    }
}
