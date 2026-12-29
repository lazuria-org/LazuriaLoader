package lazuria.mods.patches.betterthanwolves;

import lazuria.api.AdapterContext;
import lazuria.mods.patches.HostedMod;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** The three Beta cart numbers cannot represent a tank, its contents or its filter. */
public final class DispenserPatch extends HostedMod implements Opcodes {
    private static final String SHA = "43b33e3e5dd79120141b3e7dc052afe4f091e639df2cd3512f1ecfd2a4ebd325";

    @Override
    public String id() {
        return "mod-patch.dispenser-carts";
    }

    @Override
    public void configure(AdapterContext context) {
        if (context.archives().stream().anyMatch(a -> "bridge-1.2.5".equals(context.ownerOf(a)))) {
            patch(context, SHA, DispenserPatch::leaveCart, "FCBlockBlockDispenser");
        }
    }

    static boolean leaveCart(ClassNode node) {
        for (MethodNode m : node.methods) {
            if (!m.name.equals("ConsumeEntityAtTargetLoc")) {
                continue;
            }
            VarInsnNode kind = null;
            boolean choices = false;
            for (AbstractInsnNode i : m.instructions.toArray()) {
                if (i.getOpcode() == ISTORE && ((VarInsnNode) i).var == 13 && i.getPrevious().getOpcode() == GETFIELD) {
                    kind = (VarInsnNode) i;
                }
                if (kind != null && i.getOpcode() == LOOKUPSWITCH) {
                    choices = true;
                }
                if (choices && i.getOpcode() == GOTO) {
                    // A handled target also stops the dispenser taking the rail underneath it.
                    InsnList protect = new InsnList();
                    protect.add(new VarInsnNode(ALOAD, 12));
                    protect.add(new MethodInsnNode(INVOKEVIRTUAL, "java/lang/Object", "getClass", "()Ljava/lang/Class;", false));
                    protect.add(new MethodInsnNode(INVOKESTATIC, "lazuria/mods/bridge125/api/era/CodeSources",
                            "translated", "(Ljava/lang/Class;)Z", false));
                    protect.add(new JumpInsnNode(IFNE, ((JumpInsnNode) i).label));
                    m.instructions.insert(kind, protect);
                    return true;
                }
            }
        }
        return false;
    }
}
