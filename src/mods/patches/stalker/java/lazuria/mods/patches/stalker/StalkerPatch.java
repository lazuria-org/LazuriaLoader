package lazuria.mods.patches.stalker;

import lazuria.api.AdapterContext;
import lazuria.mods.patches.HostedMod;
import lazuria.mods.patches.PersonalFields;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** The stalker chooses its victim before asking a helper to wake or freeze that player. */
public final class StalkerPatch extends HostedMod implements Opcodes {
    private static final String SHA = "99476886cd28275987f9466d891ca6269752ad4c0b452b378b305ab6fd5306c7";

    @Override
    public String id() {
        return "mod-patch.stalker-victim";
    }

    @Override
    public void configure(AdapterContext context) {
        String player = context.mappings().mapClass("official", "gs");
        String local = context.mappings().mapDescriptor("official", "Ldc;");
        patchAt(context, SHA, -2, n -> victim(n, player, local), "HerobrineStalker", "mod_sucker");
    }

    static boolean victim(ClassNode node, String player, String local) {
        boolean hook = node.name.equals("mod_sucker");
        int changed = 0;
        for (MethodNode m : node.methods) {
            if (!m.name.equals("sleepAttack") && !m.name.equals("freeze")) {
                continue;
            }
            for (AbstractInsnNode i : m.instructions.toArray()) {
                if (i.getOpcode() != GETFIELD || !((FieldInsnNode) i).desc.equals(local)
                        || i.getPrevious().getOpcode() != INVOKESTATIC) {
                    continue;
                }
                // Both the view fields and the wake call are declared on the base player.
                AbstractInsnNode use = i.getNext();
                if (use instanceof MethodInsnNode) {
                    ((MethodInsnNode) use).owner = player;
                } else {
                    if (!(use instanceof FieldInsnNode)) {
                        use = use.getNext();
                    }
                    if (!(use instanceof FieldInsnNode)) {
                        return false;
                    }
                    ((FieldInsnNode) use).owner = player;
                }
                m.instructions.remove(i.getPrevious());
                m.instructions.set(i, new VarInsnNode(ALOAD, 1));
                changed++;
            }
        }
        // The hook has already saved the current player in slot two. Hits arrive outside replay.
        return (hook || changed == 6) && PersonalFields.split(node,
                (o, f) -> o.equals("mod_sucker") && f.equals("timeInPortal"),
                (m, code) -> code.add(new VarInsnNode(ALOAD, hook ? 2 : 1)));
    }
}
