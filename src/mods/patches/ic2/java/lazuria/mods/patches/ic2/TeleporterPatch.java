package lazuria.mods.patches.ic2;

import lazuria.api.AdapterContext;
import lazuria.api.Mappings;
import lazuria.mods.patches.InventoryPatch;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/** The dedicated host's empty chunk cannot tell either end of a link whether the other still stands. */
public final class TeleporterPatch extends InventoryPatch {
    @Override
    public String id() {
        return "mod-patch.ic2-teleporter";
    }

    @Override
    public void configure(AdapterContext context) {
        install(context, TradePatch.SHA, "ic2/common/TileEntityTeleporter", TeleporterPatch::waitForChunk);
        install(context, TradePatch.SHA, "ic2/common/ItemFrequencyTransmitter", TeleporterPatch::waitForChunk);
    }

    public static boolean waitForChunk(ClassNode node, Mappings names) {
        boolean remote = node.name.endsWith("/ItemFrequencyTransmitter");
        String empty = names.mapClass("intermediary", "net/minecraft/unmapped/C_93318205");
        for (MethodNode m : node.methods) {
            LabelNode pause = null;
            for (AbstractInsnNode i : m.instructions.toArray()) {
                // Reuse the transmitter's handled return or the machine's inactive tick.
                if (remote ? calls(i, "isSimulating") : i.getOpcode() == Opcodes.GETFIELD
                        && ((FieldInsnNode) i).name.equals("targetSet")) {
                    if (i.getNext().getOpcode() == Opcodes.IFEQ) {
                        pause = ((JumpInsnNode) i.getNext()).label;
                    }
                }
                if (pause != null && calls(i, "getOrLoadChunk") && i.getNext().getOpcode() == Opcodes.ASTORE) {
                    VarInsnNode saved = (VarInsnNode) i.getNext();
                    InsnList check = new InsnList();
                    check.add(new VarInsnNode(Opcodes.ALOAD, saved.var));
                    check.add(new JumpInsnNode(Opcodes.IFNULL, pause));
                    check.add(new VarInsnNode(Opcodes.ALOAD, saved.var));
                    check.add(new TypeInsnNode(Opcodes.INSTANCEOF, empty));
                    check.add(new JumpInsnNode(Opcodes.IFNE, pause));
                    m.instructions.insert(saved, check);
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean calls(AbstractInsnNode i, String name) {
        return i.getOpcode() == Opcodes.INVOKESTATIC && ((MethodInsnNode) i).name.equals(name);
    }
}
