package lazuria.mods.patches.aether;

import lazuria.api.AdapterContext;
import lazuria.api.Mappings;
import lazuria.mods.patches.HostedMod;
import org.objectweb.asm.Label;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/** In a screen that leaves time running, typing the lore key gave the player another book. */
public final class LorePatch extends HostedMod implements Opcodes {
    private static final String SHA = "e5262b6e8a8e06d9e97a6b93858ec239345308088b2daf6f2cd0310e196bb955";

    @Override
    public String id() {
        return "mod-patch.lore-key";
    }

    @Override
    public void configure(AdapterContext context) {
        inWorld(context, SHA, 1, n -> onlyInWorld(n, context.mappings()), "mod_Aether");
    }

    /** Leave ModLoader's key history and the bindings that belong to screens alone. */
    static boolean onlyInWorld(ClassNode node, Mappings names) {
        for (MethodNode m : node.methods) {
            if (m.name.equals("KeyboardEvent") && m.desc.equals(names.mapDescriptor("official", "(Lqb;)V"))) {
                MethodNode check = new MethodNode();
                Label play = new Label();
                check.visitInsn(ACONST_NULL);
                check.visitMethodInsn(INVOKESTATIC, "ModLoader", "isGUIOpen", "(Ljava/lang/Class;)Z", false);
                check.visitJumpInsn(IFNE, play);
                check.visitInsn(RETURN);
                check.visitLabel(play);
                if ((node.version & 0xffff) >= V1_6) {
                    check.visitFrame(F_SAME, 0, null, 0, null);
                }
                m.instructions.insert(check.instructions);
                return true;
            }
        }
        return false;
    }
}
