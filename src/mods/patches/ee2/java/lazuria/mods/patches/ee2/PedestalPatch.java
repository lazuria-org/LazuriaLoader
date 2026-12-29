package lazuria.mods.patches.ee2;

import lazuria.api.AdapterContext;
import lazuria.mods.patches.HostedMod;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** A moving bystander can become the nearest player between any two ticks of the watch. */
public final class PedestalPatch extends HostedMod {
    private static final String SHA = "29e39dac91c7753bfc67a49741a96b827f2e38edbcf84de49195c57630c70695";

    @Override
    public String id() {
        return "mod-patch.pedestal-player";
    }

    @Override
    public void configure(AdapterContext context) {
        patch(context, SHA, PedestalPatch::select, "ee/TilePedestal", "era125/ee/TilePedestal");
    }

    static boolean select(ClassNode node) {
        for (FieldNode field : node.fields) {
            if (field.name.equals("activationPlayer")) {
                for (MethodNode m : node.methods) {
                    if (m.name.equals("doWatch") && m.desc.equals("()V")) {
                        return exclude(node.name, m, field);
                    }
                }
            }
        }
        return false;
    }

    /** The query accepts a null exclusion. Redstone has no player to spare. */
    private static boolean exclude(String owner, MethodNode m, FieldNode user) {
        for (AbstractInsnNode i : m.instructions) {
            if (i.getOpcode() != Opcodes.INVOKESTATIC || !(i.getNext() instanceof FieldInsnNode)) {
                continue;
            }
            FieldInsnNode f = (FieldInsnNode) i.getNext();
            if (f.getOpcode() != Opcodes.GETFIELD || !((MethodInsnNode) i).desc.equals("()L" + f.owner + ";")) {
                continue;
            }
            AbstractInsnNode end = f.getNext();
            // The local-player rule may already have asked for the nearest player here.
            if (end instanceof VarInsnNode && end.getNext() instanceof MethodInsnNode
                    && ((MethodInsnNode) end.getNext()).owner.equals("lazuria/multiplayer/modcode/ModLocalPlayer")
                    && end.getNext().getNext().getOpcode() == Opcodes.CHECKCAST) {
                end = end.getNext().getNext().getNext();
            }
            m.instructions.insertBefore(i, new VarInsnNode(Opcodes.ALOAD, 0));
            m.instructions.insertBefore(i, new FieldInsnNode(Opcodes.GETFIELD, owner, user.name, user.desc));
            while (i != end) {
                AbstractInsnNode next = i.getNext();
                m.instructions.remove(i);
                i = next;
            }
            return true;
        }
        return false;
    }
}
