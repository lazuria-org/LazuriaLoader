package lazuria.mods.patches.ee2;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

public final class ArrowTests implements Opcodes {
    public static void testPedestalSuppliesItsOwnShooterBeforeSpawn() {
        ClassNode arrow = new ClassNode();
        arrow.name = "era125/ee/EntityGrimArrow";
        String desc = "(LWorld;DDD)V";
        MethodNode init = new MethodNode(0, "<init>", desc, null, null);
        init.visitFieldInsn(PUTFIELD, arrow.name, "shooter", "LLiving;");
        arrow.methods.add(init);
        ClassNode tile = new ClassNode();
        tile.name = "era125/ee/TilePedestal";
        tile.visitField(0, "activationPlayer", "LPlayer;", null, null);
        MethodNode launch = new MethodNode(0, "ShootArrowAt", "()V", null, null);
        launch.visitMethodInsn(INVOKESPECIAL, arrow.name, "<init>", desc, false);
        launch.visitVarInsn(ASTORE, 1);
        tile.methods.add(launch);
        if (!ArrowPatch.credit(arrow) || !ArrowPatch.credit(tile)) {
            throw new AssertionError("missed the shooter");
        }
        FieldInsnNode user = (FieldInsnNode) launch.instructions.get(3);
        MethodInsnNode set = (MethodInsnNode) launch.instructions.get(4);
        if (!user.name.equals("activationPlayer") || !set.name.equals(arrow.methods.get(1).name)
                || !set.desc.equals(arrow.methods.get(1).desc) || launch.instructions.get(5).getOpcode() != ASTORE) {
            throw new AssertionError("projectile reached the world without its shooter");
        }
    }
}
