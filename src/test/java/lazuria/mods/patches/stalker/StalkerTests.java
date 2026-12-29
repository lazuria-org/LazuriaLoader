package lazuria.mods.patches.stalker;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

public final class StalkerTests implements Opcodes {
    public static void testFreezeAndSleepFollowTheChosenVictim() {
        ClassNode helper = new ClassNode();
        helper.name = "Helper";
        for (String name : new String[] {"freeze", "sleepAttack"}) {
            MethodNode m = new MethodNode(0, name, "(LPlayer;)V", null, null);
            helper.methods.add(m);
            for (int i = 0; i < 3; i++) {
                m.visitMethodInsn(INVOKESTATIC, "Loader", "game", "()LGame;", false);
                m.visitFieldInsn(GETFIELD, "Game", "player", "LLocal;");
                m.visitFieldInsn(GETFIELD, "Local", "time", "F");
                m.visitFieldInsn(PUTSTATIC, "mod_sucker", "timeInPortal", "F");
            }
        }
        if (!StalkerPatch.victim(helper, "Player", "LLocal;")) {
            throw new AssertionError("helper missed");
        }
        for (MethodNode m : helper.methods) {
            int uses = 0;
            for (AbstractInsnNode i : m.instructions) {
                if (i.getOpcode() == ALOAD && ((VarInsnNode) i).var == 1) {
                    uses++;
                }
            }
            if (uses != 6) {
                throw new AssertionError("both the view and the timer must follow the victim");
            }
        }
    }
}
