package lazuria.mods.patches.swarm;

import lazuria.api.AdapterContext;
import lazuria.api.Mappings;
import lazuria.mods.patches.HostedMod;
import org.objectweb.asm.Label;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** The swarm's own save and load are reversed. Its parent already goes the right way. */
public final class SwarmPatch extends HostedMod implements Opcodes {
    private static final String SHA = "5f6edb0cb7bd89961c93fff79b42023d27dab15239f2692628522985a4943031";

    @Override
    public String id() {
        return "mod-patch.swarm-save";
    }

    @Override
    public void configure(AdapterContext context) {
        inWorld(context, SHA, 1, n -> repair(n, context.mappings()), "BeeSwarmBee");
    }

    static boolean repair(ClassNode node, Mappings names) {
        String desc = names.mapDescriptor("official", "(Lnu;)V");
        String load = names.mapMethod("official", "sn", "a", "(Lnu;)V");
        String save = names.mapMethod("official", "sn", "b", "(Lnu;)V");
        MethodNode reader = null;
        MethodNode writer = null;
        for (MethodNode m : node.methods) {
            if (m.desc.equals(desc)) {
                if (m.name.equals(save)) {
                    reader = m;
                } else if (m.name.equals(load)) {
                    writer = m;
                }
            }
        }
        MethodInsnNode readParent = parent(node, reader);
        MethodInsnNode writeParent = parent(node, writer);
        if (readParent == null || writeParent == null) {
            return false;
        }
        reader.name = readParent.name = load;
        writer.name = writeParent.name = save;
        // Old saves held none of the swarm data. Keep a fresh bee's speed and lifetime in that case.
        MethodNode check = new MethodNode();
        Label saved = new Label();
        check.visitVarInsn(ALOAD, 1);
        check.visitLdcInsn("Life");
        String test = "(Ljava/lang/String;)Z";
        check.visitMethodInsn(INVOKEVIRTUAL, names.mapClass("official", "nu"),
                names.mapMethod("official", "nu", "b", test), test, false);
        check.visitJumpInsn(IFNE, saved);
        check.visitInsn(RETURN);
        check.visitLabel(saved);
        if ((node.version & 0xffff) >= V1_6) {
            check.visitFrame(F_SAME, 0, null, 0, null);
        }
        reader.instructions.insert(readParent, check.instructions);
        return true;
    }

    private static MethodInsnNode parent(ClassNode node, MethodNode m) {
        if (m != null) {
            for (AbstractInsnNode i : m.instructions) {
                if (i.getOpcode() == INVOKESPECIAL) {
                    MethodInsnNode call = (MethodInsnNode) i;
                    if (node.superName.equals(call.owner) && m.name.equals(call.name) && m.desc.equals(call.desc)) {
                        return call;
                    }
                }
            }
        }
        return null;
    }
}
