package lazuria.mods.patches.netherstorage;

import lazuria.api.AdapterContext;
import lazuria.mods.patches.HostedMod;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** Saving the first chest in a chunk saves every label. A second inventory edit is a different save. */
public final class StoragePatch extends HostedMod implements Opcodes {
    private static final String SHA = "029aa5c6e38af52fa1cc59c3e4ef57efd82b24729a24e408de669f387843d59b";
    private static final String MOD = "mod_NetherStorage";
    private static final String SAVE = "saveStorage";
    private static final String CHANGE = "lazuria$changed";

    @Override
    public String id() {
        return "mod-patch.nether-storage";
    }

    @Override
    public void configure(AdapterContext context) {
        patch(context, SHA, StoragePatch::changes, MOD, "R2MapInvImpl", "R2TileEntityNetherStorage");
    }

    static boolean changes(ClassNode node) {
        boolean changed = false;
        for (MethodNode m : node.methods) {
            if (m.name.equals(SAVE)) {
                return separate(node, m);
            }
            // Only the dirty callbacks and a count change in the tile tick. Chunk writes take an NBT argument.
            if (m.desc.equals("()V") && !m.name.startsWith("<")) {
                for (AbstractInsnNode i : m.instructions) {
                    if (i.getOpcode() == INVOKESTATIC) {
                        MethodInsnNode call = (MethodInsnNode) i;
                        if (call.owner.equals(MOD) && call.name.equals(SAVE)) {
                            call.name = CHANGE;
                            changed = true;
                        }
                    }
                }
            }
        }
        return changed;
    }

    /** Invalidate the tick throttle in the class that owns it. Leave ordinary duplicate saves cheap. */
    private static boolean separate(ClassNode node, MethodNode save) {
        for (AbstractInsnNode i : save.instructions) {
            if (i.getOpcode() == GETSTATIC && ((FieldInsnNode) i).name.equals("prevSaveTime")) {
                MethodNode edit = new MethodNode(ACC_PUBLIC | ACC_STATIC, CHANGE, save.desc, null, null);
                edit.visitLdcInsn(Long.MIN_VALUE);
                edit.visitFieldInsn(PUTSTATIC, node.name, "prevSaveTime", "J");
                edit.visitVarInsn(ALOAD, 0);
                edit.visitMethodInsn(INVOKESTATIC, node.name, SAVE, save.desc, false);
                edit.visitInsn(RETURN);
                node.methods.add(edit);
                return true;
            }
        }
        return false;
    }
}
