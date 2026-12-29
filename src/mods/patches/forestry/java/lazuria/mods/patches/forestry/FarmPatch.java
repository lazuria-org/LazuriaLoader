package lazuria.mods.patches.forestry;

import lazuria.api.AdapterContext;
import lazuria.api.Mappings;
import lazuria.mods.patches.InventoryPatch;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/** Keep each farm's choice of output slots, pipe priority, neighbours and double chests. */
public final class FarmPatch extends InventoryPatch {
    @Override
    public String id() {
        return "mod-patch.farm-outputs";
    }

    @Override
    public void configure(AdapterContext context) {
        install(context, StoragePatch.SHA, "forestry/cultivation/planters/Planter", FarmPatch::crops);
        install(context, StoragePatch.SHA, "forestry/cultivation/harvesters/Harvester", FarmPatch::crops);
    }

    public static boolean crops(ClassNode node, Mappings names) {
        FieldInsnNode tile = null;
        MethodInsnNode chest = null;
        MethodNode dump = null;
        JumpInsnNode skip = null;
        JumpInsnNode allowed = null;
        FieldInsnNode outputs = null;
        for (MethodNode m : node.methods) {
            for (AbstractInsnNode i : m.instructions) {
                if (m.name.equals("dumpStash") && i.getOpcode() == Opcodes.GETFIELD
                        && ((FieldInsnNode) i).name.equals("tile")) {
                    tile = (FieldInsnNode) i;
                }
                if (!m.name.equals("dumpToInventory")) {
                    continue;
                }
                dump = m;
                if (i.getOpcode() == Opcodes.GETFIELD && ((FieldInsnNode) i).desc.startsWith("[L")) {
                    outputs = (FieldInsnNode) i;
                }
                if (i.getOpcode() == Opcodes.INVOKESTATIC && ((MethodInsnNode) i).name.equals("getChest")) {
                    chest = (MethodInsnNode) i;
                }
                if (i.getOpcode() == Opcodes.INSTANCEOF && ((TypeInsnNode) i).desc.endsWith("/TilePlanter")
                        && i.getNext().getOpcode() == Opcodes.IFEQ) {
                    allowed = (JumpInsnNode) i.getNext();
                    AbstractInsnNode jump = allowed.getNext();
                    while (jump.getOpcode() < 0) {
                        jump = jump.getNext();
                    }
                    if (jump.getOpcode() == Opcodes.GOTO) {
                        skip = (JumpInsnNode) jump;
                    }
                }
            }
        }
        if (tile == null || outputs == null || skip == null || node.name.endsWith("/Harvester") != (chest != null)) {
            return false;
        }
        // Replace only the insertion between the planter exclusion and the next neighbour.
        AbstractInsnNode start = allowed.label;
        // Keep the frame at the branch destination, including when a line number comes first.
        while (start.getNext().getOpcode() < 0 && start.getNext() != skip.label) {
            start = start.getNext();
        }
        for (AbstractInsnNode at = start.getNext(); at != skip.label;) {
            if (at == null) {
                return false;
            }
            AbstractInsnNode next = at.getNext();
            dump.instructions.remove(at);
            at = next;
        }
        InsnList send = new InsnList();
        send.add(new VarInsnNode(Opcodes.ALOAD, 0));
        send.add(tile.clone(null));
        send.add(new VarInsnNode(Opcodes.ALOAD, 1));
        send.add(new VarInsnNode(Opcodes.ILOAD, 3));
        send.add(new InsnNode(Opcodes.AALOAD));
        if (chest != null) {
            send.add(chest.clone(null));
        }
        send.add(new VarInsnNode(Opcodes.ALOAD, 0));
        send.add(outputs.clone(null));
        send.add(new VarInsnNode(Opcodes.ILOAD, 2));
        String types = "(Lnet/minecraft/unmapped/C_40735137;L" + INVENTORY + ";[L" + STACK + ";I)V";
        send.add(new MethodInsnNode(Opcodes.INVOKESTATIC, ERA + "Inventories", "storeOutput",
                names.mapDescriptor("intermediary", types), false));
        dump.instructions.insert(start, send);
        dump.localVariables = null;
        return true;
    }
}
