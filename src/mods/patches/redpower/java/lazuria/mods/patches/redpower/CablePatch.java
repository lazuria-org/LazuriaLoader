package lazuria.mods.patches.redpower;

import java.util.Arrays;
import lazuria.api.AdapterContext;
import lazuria.api.Archive;
import lazuria.api.Mappings;
import lazuria.mods.patches.HostedMod;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** A missing channel array reads back as an empty one. The cable tests only for null. */
public final class CablePatch extends HostedMod implements Opcodes {
    private static final String SHA = "a2f87ae3bfd3e81e4774592eccd0039b84789739fc232a61443457ca1070bb01";
    private static final String CABLE = "eloraam/wiring/TileCable";

    @Override
    public String id() {
        return "mod-patch.cable-channels";
    }

    @Override
    public void configure(AdapterContext context) {
        // Only the 1.2.5 build moves when the classic cable is present.
        boolean classic = context.archives().stream().anyMatch(a -> a.has(CABLE + ".class")
                && (a.origin() == Archive.Origin.JARMODS || "jarmod".equals(context.ownerOf(a))
                || "modloader".equals(context.ownerOf(a))));
        inWorld(context, SHA, 1, n -> load(n, context.mappings()),
                classic ? new String[] {"era125/" + CABLE} : new String[] {CABLE, "era125/" + CABLE});
    }

    static boolean load(ClassNode node, Mappings names) {
        for (MethodNode m : node.methods) {
            if (!m.desc.equals(names.mapDescriptor("official", "(Lnu;)V"))
                    || !m.name.equals(names.mapMethod("official", "ow", "a", "(Lnu;)V"))) {
                continue;
            }
            for (AbstractInsnNode i : m.instructions) {
                if (i instanceof LdcInsnNode && "pwrs".equals(((LdcInsnNode) i).cst)
                        && i.getNext() instanceof MethodInsnNode
                        && ((MethodInsnNode) i.getNext()).desc.equals("(Ljava/lang/String;)[B")) {
                    m.instructions.insert(i.getNext(), new MethodInsnNode(INVOKESTATIC, Type.getInternalName(CablePatch.class),
                            "channels", "([B)[B", false));
                    return true;
                }
            }
        }
        return false;
    }

    /** The missing tail has the same unpowered channels as a fresh cable. */
    public static byte[] channels(byte[] stored) {
        return stored != null && stored.length < 16 ? Arrays.copyOf(stored, 16) : stored;
    }
}
