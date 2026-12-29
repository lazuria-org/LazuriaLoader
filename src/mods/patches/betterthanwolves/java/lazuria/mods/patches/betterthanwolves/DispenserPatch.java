package lazuria.mods.patches.betterthanwolves;

import lazuria.api.AdapterContext;
import lazuria.mods.patches.GuestMessages;
import lazuria.mods.patches.HostedMod;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** The three Beta cart numbers cannot represent a tank, its contents or its filter. */
public final class DispenserPatch extends HostedMod implements Opcodes {
    private static final String SHA = "43b33e3e5dd79120141b3e7dc052afe4f091e639df2cd3512f1ecfd2a4ebd325";
    private static final String SECOND = "7ca75bf63a1efbf039b28775e458399a3933ed6f7c92d9fd7c8276f133e92504";
    private static final String THIRD = "b9cc91e34ba08677cf865e730946f81b22cd275b99bcdd320a5413bf08ff8cfe";

    @Override
    public String id() {
        return "mod-patch.dispenser-carts";
    }

    @Override
    public void configure(AdapterContext context) {
        if (context.archives().stream().anyMatch(a -> "bridge-1.2.5".equals(context.ownerOf(a)))) {
            String version = GuestMessages.plays(context, SHA) ? SHA : GuestMessages.plays(context, SECOND) ? SECOND : THIRD;
            inWorld(context, version, 1, DispenserPatch::leaveCart, "FCBlockBlockDispenser");
        }
    }

    static boolean leaveCart(ClassNode node) {
        for (MethodNode m : node.methods) {
            if (!m.name.equals("ConsumeEntityAtTargetLoc")) {
                continue;
            }
            VarInsnNode kind = null;
            VarInsnNode cart = null;
            boolean choices = false;
            for (AbstractInsnNode i : m.instructions.toArray()) {
                // Two builds exchange the cart and type locals. Follow the receiver of the type read.
                if (!choices && i.getOpcode() == ISTORE && i.getPrevious().getOpcode() == GETFIELD
                        && ((FieldInsnNode) i.getPrevious()).desc.equals("I")
                        && i.getPrevious().getPrevious().getOpcode() == ALOAD) {
                    kind = (VarInsnNode) i;
                    cart = (VarInsnNode) i.getPrevious().getPrevious();
                }
                if (kind != null && i.getOpcode() == LOOKUPSWITCH && i.getPrevious().getOpcode() == ILOAD
                        && ((VarInsnNode) i.getPrevious()).var == kind.var) {
                    choices = true;
                }
                if (choices && i.getOpcode() == GOTO) {
                    // A handled target also stops the dispenser taking the rail underneath it.
                    InsnList protect = new InsnList();
                    protect.add(cart.clone(null));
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
