package lazuria.mods.patches.clay;

import lazuria.api.AdapterContext;
import lazuria.api.Mappings;
import lazuria.mods.patches.HostedMod;
import lazuria.mods.patches.PersonalFields;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** Both releases set one cooldown on the entire mod when anyone uses a disruptor. */
public final class DisruptorPatch extends HostedMod implements Opcodes {
    private static final String SHA = "49ca4f5513b7f3b6ad6f497929030ac1d52e7dd92a535e907af9abbb9271ff0e";
    private static final String MOD = "mod_ClayMan";
    private static final String TIME = "waveTime";

    @Override
    public String id() {
        return "mod-patch.disruptor";
    }

    @Override
    public void configure(AdapterContext context) {
        patch(context, SHA, n -> separate(n, context.mappings()), MOD, "ItemClayDisruptor");
    }

    static boolean separate(ClassNode node, Mappings names) {
        for (MethodNode m : node.methods) {
            if (!m.name.equals("OnTickInGame")) {
                continue;
            }
            boolean wave = false;
            boolean screen = false;
            for (AbstractInsnNode i : m.instructions) {
                if (i instanceof FieldInsnNode) {
                    wave |= TIME.equals(((FieldInsnNode) i).name);
                    screen |= i.getOpcode() == GETFIELD;
                }
            }
            if (wave && !screen) {
                // The earlier hook has no player read. The side split calls it only once.
                m.instructions.clear();
                m.localVariables = null;
                m.visitLdcInsn(MOD + "." + TIME);
                m.visitMethodInsn(INVOKESTATIC, "lazuria/mods/patches/PersonalFields", "countDown", "(Ljava/lang/String;)V", false);
                m.visitInsn(ICONST_1);
                m.visitInsn(IRETURN);
                return true;
            }
        }
        // The later hook already runs per player to change the view of the one that fired.
        return PersonalFields.split(node, names, (owner, field) -> MOD.equals(owner) && TIME.equals(field));
    }
}
