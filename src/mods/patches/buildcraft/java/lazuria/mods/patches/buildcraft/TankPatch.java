package lazuria.mods.patches.buildcraft;

import lazuria.api.AdapterContext;
import lazuria.api.Mappings;
import lazuria.mods.patches.InventoryPatch;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** A held container cannot keep the leftover liquid. A pipe can. */
public final class TankPatch extends InventoryPatch implements Opcodes {
    private static final String POUR = "lazuria$pour";

    @Override
    public String id() {
        return "mod-patch.tank-containers";
    }

    @Override
    public void configure(AdapterContext context) {
        install(context, WorkbenchPatch.FACTORY, "buildcraft/factory/BlockTank", TankPatch::pour);
        install(context, WorkbenchPatch.FACTORY, "buildcraft/factory/BlockRefinery", TankPatch::pour);
    }

    public static boolean pour(ClassNode node, Mappings names) {
        for (MethodNode m : node.methods) {
            boolean held = false;
            for (AbstractInsnNode i : m.instructions.toArray()) {
                if (i.getOpcode() == INVOKESTATIC && ((MethodInsnNode) i).name.equals("getLiquidForFilledItem")) {
                    held = true;
                }
                if (!held || i.getOpcode() != INVOKEVIRTUAL) {
                    continue;
                }
                MethodInsnNode call = (MethodInsnNode) i;
                if (call.name.equals("fill") && call.desc.startsWith("(L") && call.desc.endsWith("Orientations;IIZ)I")
                        && i.getPrevious().getOpcode() == ICONST_1) {
                    String desc = "(L" + call.owner + ";" + call.desc.substring(1);
                    m.instructions.set(call, new MethodInsnNode(INVOKESTATIC, node.name, POUR, desc, false));
                    whole(node.visitMethod(ACC_PRIVATE | ACC_STATIC | ACC_SYNTHETIC, POUR, desc, null, null), call);
                    return true;
                }
            }
        }
        return false;
    }

    private static void whole(MethodVisitor m, MethodInsnNode call) {
        Label fits = new Label();
        m.visitCode();
        fill(m, call, false);
        m.visitVarInsn(ILOAD, 2);
        m.visitJumpInsn(IF_ICMPEQ, fits);
        m.visitInsn(ICONST_0);
        m.visitInsn(IRETURN);
        m.visitLabel(fits);
        m.visitFrame(F_SAME, 0, null, 0, null);
        fill(m, call, true);
        m.visitInsn(IRETURN);
        m.visitMaxs(5, 5);
        m.visitEnd();
    }

    private static void fill(MethodVisitor m, MethodInsnNode call, boolean commit) {
        m.visitVarInsn(ALOAD, 0);
        m.visitVarInsn(ALOAD, 1);
        m.visitVarInsn(ILOAD, 2);
        m.visitVarInsn(ILOAD, 3);
        m.visitInsn(commit ? ICONST_1 : ICONST_0);
        m.visitMethodInsn(INVOKEVIRTUAL, call.owner, call.name, call.desc, false);
    }
}
