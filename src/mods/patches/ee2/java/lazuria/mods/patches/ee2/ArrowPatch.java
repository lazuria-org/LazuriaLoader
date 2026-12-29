package lazuria.mods.patches.ee2;

import lazuria.api.AdapterContext;
import lazuria.mods.patches.HostedMod;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** Only the pedestal fires by coordinates. A held ring supplies its shooter directly. */
public final class ArrowPatch extends HostedMod implements Opcodes {
    private static final String SET = "lazuria$from";
    private static final String DESC = "(Ljava/lang/Object;)V";

    @Override
    public String id() {
        return "mod-patch.pedestal-arrow";
    }

    @Override
    public void configure(AdapterContext context) {
        patch(context, PedestalPatch.SHA, ArrowPatch::credit, "ee/TilePedestal", "era125/ee/TilePedestal",
                "ee/EntityGrimArrow", "era125/ee/EntityGrimArrow");
    }

    static boolean credit(ClassNode node) {
        for (MethodNode m : node.methods) {
            if (m.name.equals("<init>") && m.desc.endsWith(";DDD)V")) {
                for (AbstractInsnNode i : m.instructions) {
                    if (i.getOpcode() == PUTFIELD && ((FieldInsnNode) i).name.equals("shooter")) {
                        setter(node, (FieldInsnNode) i);
                        return true;
                    }
                }
            }
            if (m.name.equals("ShootArrowAt")) {
                for (FieldNode field : node.fields) {
                    if (field.name.equals("activationPlayer")) {
                        return launch(node, m, field);
                    }
                }
            }
        }
        return false;
    }

    private static boolean launch(ClassNode node, MethodNode m, FieldNode field) {
        for (AbstractInsnNode i : m.instructions) {
            if (i.getOpcode() == INVOKESPECIAL && ((MethodInsnNode) i).owner.endsWith("/EntityGrimArrow")
                    && ((MethodInsnNode) i).desc.endsWith(";DDD)V")) {
                InsnList set = new InsnList();
                set.add(new InsnNode(DUP));
                set.add(new VarInsnNode(ALOAD, 0));
                set.add(new FieldInsnNode(GETFIELD, node.name, field.name, field.desc));
                set.add(new MethodInsnNode(INVOKEVIRTUAL, ((MethodInsnNode) i).owner, SET, DESC, false));
                m.instructions.insert(i, set);
                return true;
            }
        }
        return false;
    }

    /** The projectile class already has access to the inherited field, unlike the tile. */
    private static void setter(ClassNode node, FieldInsnNode shooter) {
        MethodNode set = new MethodNode(ACC_PUBLIC, SET, DESC, null, null);
        node.methods.add(set);
        set.visitVarInsn(ALOAD, 0);
        set.visitVarInsn(ALOAD, 1);
        set.visitTypeInsn(CHECKCAST, Type.getType(shooter.desc).getInternalName());
        set.instructions.add(shooter.clone(null));
        set.visitInsn(RETURN);
    }
}
