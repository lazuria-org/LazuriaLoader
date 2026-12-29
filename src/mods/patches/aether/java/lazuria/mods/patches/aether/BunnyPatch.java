package lazuria.mods.patches.aether;

import lazuria.api.AdapterContext;
import lazuria.mods.patches.HostedMod;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * An Aerbunny on a guest's head slows its fall and leaps with it on the guest's own client (rule {@code entities.on-a-head},
 * {@code HeadMob}). Its field {@code grab} says it was let go in the air, when its code does not roam: so it is told
 * while its code for a carrier runs there.
 */
public final class BunnyPatch extends HostedMod implements Opcodes {
    private static final String SHA = "e5262b6e8a8e06d9e97a6b93858ec239345308088b2daf6f2cd0310e196bb955";
    private static final String CARRIED = "lazuria/multiplayer/game/joined/HeadMob";

    @Override
    public String id() {
        return "mod-patch.aether-bunny";
    }

    @Override
    public void configure(AdapterContext context) {
        inWorld(context, SHA, 1, BunnyPatch::carries, "EntityAerbunny");
    }

    /** Before the tick of its parent, in the one method that looks for the rider it was saved with. */
    static boolean carries(ClassNode node) {
        int places = 0;
        for (MethodNode m : node.methods) {
            if (!m.desc.equals("()V") || !reads(m, "gotrider")) {
                continue;
            }
            for (AbstractInsnNode i : m.instructions.toArray()) {
                if (i.getOpcode() == INVOKESPECIAL && ((MethodInsnNode) i).name.equals(m.name)
                        && i.getPrevious().getOpcode() == ALOAD) {
                    InsnList add = new InsnList();
                    for (String step : new String[] {"keeps", "acts"}) {
                        add.add(new VarInsnNode(ALOAD, 0));
                        add.add(new VarInsnNode(ALOAD, 0));
                        add.add(new VarInsnNode(ALOAD, 0));
                        add.add(new FieldInsnNode(GETFIELD, node.name, "grab", "Z"));
                        add.add(new MethodInsnNode(INVOKESTATIC, CARRIED, step, "(Ljava/lang/Object;Z)Z", false));
                        add.add(new FieldInsnNode(PUTFIELD, node.name, "grab", "Z"));
                    }
                    m.instructions.insertBefore(i.getPrevious(), add);
                    places++;
                }
            }
        }
        return places == 1;
    }

    private static boolean reads(MethodNode m, String field) {
        for (AbstractInsnNode i : m.instructions.toArray()) {
            if (i.getOpcode() == GETFIELD && ((FieldInsnNode) i).name.equals(field)) {
                return true;
            }
        }
        return false;
    }
}
