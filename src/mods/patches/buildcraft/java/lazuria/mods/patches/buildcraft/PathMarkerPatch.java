package lazuria.mods.patches.buildcraft;

import lazuria.api.AdapterContext;
import lazuria.api.Mappings;
import lazuria.mods.patches.HostedMod;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** A middle marker's two neighbours need two sets of coordinates, even when one end is not loaded yet. */
public final class PathMarkerPatch extends HostedMod implements Opcodes {
    private static final String SHA = "8bdc1bd2798ef1ead0570f19a61b1db3c776644ffeb2978da28941d976c0a085";
    private static final String MARKER = "buildcraft/builders/TilePathMarker";

    @Override
    public String id() {
        return "mod-patch.path-marker";
    }

    @Override
    public void configure(AdapterContext context) {
        inWorld(context, SHA, 1, n -> links(n, context.mappings()), MARKER, "era125/" + MARKER);
    }

    static boolean links(ClassNode node, Mappings names) {
        for (MethodNode m : node.methods) {
            if (!m.desc.equals(names.mapDescriptor("official", "(Lnu;)V"))
                    || !m.name.equals(names.mapMethod("official", "ow", "b", "(Lnu;)V"))) {
                continue;
            }
            int changed = 0;
            for (AbstractInsnNode i : m.instructions) {
                if (!(i instanceof LdcInsnNode) || !String.valueOf(((LdcInsnNode) i).cst).matches("[xyz]0")) {
                    continue;
                }
                AbstractInsnNode links = i.getNext().getNext();
                if (links.getOpcode() == GETFIELD && ((FieldInsnNode) links).name.equals("links")
                        && links.getNext().getOpcode() == ICONST_1) {
                    LdcInsnNode key = (LdcInsnNode) i;
                    key.cst = key.cst.toString().substring(0, 1) + "1";
                    changed++;
                }
            }
            return changed == 3;
        }
        return false;
    }
}
