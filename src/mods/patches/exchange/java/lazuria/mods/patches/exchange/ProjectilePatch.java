package lazuria.mods.patches.exchange;

import lazuria.api.AdapterContext;
import lazuria.mods.patches.HostedMod;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** An essence must spare the person who fired it even when another player steps in front of it. */
public final class ProjectilePatch extends HostedMod implements Opcodes {
    private static final String USER = "lazuria$shooter";
    private static final String LATER = "29e39dac91c7753bfc67a49741a96b827f2e38edbcf84de49195c57630c70695";

    @Override
    public String id() {
        return "mod-patch.essence-shooter";
    }

    @Override
    public void configure(AdapterContext context) {
        patchAt(context, EquipmentPatch.SHA, -2, ProjectilePatch::spare, "EntityLavaEssence", "EntityPhilosopherEssence",
                "EntityWaterEssence", "EntityWindEssence", "EntityPyrokinesis");
        patchAt(context, LATER, -2, ProjectilePatch::spare, "ee/EntityWaterEssence", "era125/ee/EntityWaterEssence");
    }

    static boolean spare(ClassNode node) {
        MethodNode ctor = null;
        FieldInsnNode local = null;
        MethodNode flight = null;
        for (MethodNode m : node.methods) {
            if (m.name.equals("<init>")) {
                Type[] args = Type.getArgumentTypes(m.desc);
                if (args.length >= 2 && args[0].getSort() == Type.OBJECT && args[1].getSort() == Type.OBJECT) {
                    ctor = m;
                }
                continue;
            }
            for (AbstractInsnNode i : m.instructions) {
                if (i.getOpcode() == GETFIELD && i.getPrevious() instanceof MethodInsnNode
                        && i.getPrevious().getOpcode() == INVOKESTATIC) {
                    FieldInsnNode read = (FieldInsnNode) i;
                    MethodInsnNode game = (MethodInsnNode) i.getPrevious();
                    if (!game.desc.equals("()L" + read.owner + ";") || (i.getNext().getOpcode() != IF_ACMPNE
                            && !(m.name.equals("fireBurst") && i.getNext().getOpcode() == FLOAD
                            && game.getPrevious().getOpcode() == GETFIELD))) {
                        continue;
                    }
                    if (local != null) {
                        return false;
                    }
                    local = read;
                    flight = m;
                }
            }
        }
        if (ctor == null || local == null) {
            return false;
        }
        String player = Type.getArgumentTypes(ctor.desc)[1].getDescriptor();
        node.visitField(ACC_PRIVATE | ACC_TRANSIENT, USER, player, null, null).visitEnd();
        for (AbstractInsnNode i : ctor.instructions.toArray()) {
            if (i.getOpcode() == RETURN) {
                InsnList remember = new InsnList();
                remember.add(new VarInsnNode(ALOAD, 0));
                remember.add(new VarInsnNode(ALOAD, 2));
                remember.add(new FieldInsnNode(PUTFIELD, node.name, USER, player));
                ctor.instructions.insertBefore(i, remember);
            }
        }
        flight.instructions.set(local.getPrevious(), new VarInsnNode(ALOAD, 0));
        flight.instructions.set(local, new FieldInsnNode(GETFIELD, node.name, USER, player));
        return true;
    }
}
