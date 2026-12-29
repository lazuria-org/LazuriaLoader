package lazuria.mods.patches.creeps;

import lazuria.api.AdapterContext;
import lazuria.api.Mappings;
import lazuria.mods.patches.HostedMod;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** The mount polls the physical jump key even when the rider is typing spaces into a note. */
public final class MountKeyPatch extends HostedMod implements Opcodes {
    private static final String SHA = "7dbbd628da562f49bb7370c696978ef9db37e9338e3b9661264462d2742075b6";

    @Override
    public String id() {
        return "mod-patch.mount-key";
    }

    @Override
    public void configure(AdapterContext context) {
        // A host can be showing a different screen from the rider's.
        if (context.environment().property("host.mode", "off").equals("off")) {
            inWorld(context, SHA, -1, n -> jump(n, context.mappings()), "CREEPSEntityHorseHead");
        }
    }

    static boolean jump(ClassNode node, Mappings names) {
        String rider = names.mapField("official", "sn", "aG", "Lsn;");
        for (MethodNode m : node.methods) {
            boolean mounted = false;
            for (AbstractInsnNode i : m.instructions) {
                if (i.getOpcode() == GETFIELD && rider.equals(((FieldInsnNode) i).name)) {
                    mounted = true;
                }
                if (mounted && i.getOpcode() == INVOKESTATIC && i.getNext().getOpcode() == IFEQ) {
                    MethodInsnNode call = (MethodInsnNode) i;
                    if (jumpKey(call)) {
                        JumpInsnNode up = (JumpInsnNode) i.getNext();
                        MethodNode check = new MethodNode();
                        check.visitInsn(ACONST_NULL);
                        check.visitMethodInsn(INVOKESTATIC, "ModLoader", "isGUIOpen", "(Ljava/lang/Class;)Z", false);
                        check.instructions.add(new JumpInsnNode(IFEQ, up.label));
                        m.instructions.insert(up, check.instructions);
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** On a joined client the rider rewrite can already have replaced the physical key poll. */
    private static boolean jumpKey(MethodInsnNode call) {
        if (call.owner.equals("org/lwjgl/input/Keyboard")) {
            return call.name.equals("isKeyDown") && call.desc.equals("(I)Z");
        }
        return call.owner.equals("lazuria/multiplayer/game/modcode/GuestInput")
                && (call.name.equals("riderKey") && call.desc.equals("(ILjava/lang/Object;)Z")
                || call.name.equals("keyDown") && call.desc.equals("(I)Z"));
    }
}
