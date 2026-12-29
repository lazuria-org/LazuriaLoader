package lazuria.mods.patches.ic2;

import lazuria.api.AdapterContext;
import lazuria.api.Mappings;
import lazuria.mods.patches.HostedMod;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/** IC2 charges for each tick. Saving only the fuel quality makes a canner buy the same work again. */
public final class CannerPatch extends HostedMod implements Opcodes {
    private static final String SHA = "87dc6daa69b0594512db09bb736e8eaf7a6d9c0df1d264c97bca6ba01180a98a";
    private static final String TYPE = "ic2/common/TileEntityCanner";
    private static final String KEY = "LazuriaCanning";

    @Override
    public String id() {
        return "mod-patch.canner-progress";
    }

    @Override
    public void configure(AdapterContext context) {
        inWorld(context, SHA, 1, n -> progress(n, context.mappings()), TYPE, "era125/" + TYPE);
    }

    static boolean progress(ClassNode node, Mappings names) {
        if (node.fields.stream().noneMatch(f -> f.name.equals("progress") && f.desc.equals("S"))) {
            return false;
        }
        String nbt = names.mapClass("official", "nu");
        String desc = "(L" + nbt + ";)V";
        int found = 0;
        for (MethodNode m : node.methods) {
            if (!m.desc.equals(desc)) {
                continue;
            }
            MethodNode part = new MethodNode();
            if (m.name.equals(names.mapMethod("official", "ow", "b", "(Lnu;)V"))) {
                part.visitVarInsn(ALOAD, 1);
                part.visitLdcInsn(KEY);
                part.visitVarInsn(ALOAD, 0);
                part.visitFieldInsn(GETFIELD, node.name, "progress", "S");
                String put = "(Ljava/lang/String;S)V";
                part.visitMethodInsn(INVOKEVIRTUAL, nbt, names.mapMethod("official", "nu", "a", put), put, false);
            } else if (m.name.equals(names.mapMethod("official", "ow", "a", "(Lnu;)V"))) {
                // The game's missing short is zero, as in a new canner.
                part.visitVarInsn(ALOAD, 0);
                part.visitVarInsn(ALOAD, 1);
                part.visitLdcInsn(KEY);
                String get = "(Ljava/lang/String;)S";
                part.visitMethodInsn(INVOKEVIRTUAL, nbt, names.mapMethod("official", "nu", "d", get), get, false);
                part.visitFieldInsn(PUTFIELD, node.name, "progress", "S");
            } else {
                continue;
            }
            m.instructions.insert(part.instructions);
            found++;
        }
        return found == 2;
    }
}
