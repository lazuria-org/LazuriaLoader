package lazuria.mods.patches.ic2;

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
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

public final class PowerPathPatch extends InventoryPatch {
    @Override
    public String id() {
        return "mod-patch.ic2-power-path";
    }

    @Override
    public void configure(AdapterContext context) {
        install(context, TradePatch.SHA, "ic2/common/EnergyNet", PowerPathPatch::routes);
    }

    public static boolean routes(ClassNode node, Mappings names) {
        String tile = "L" + names.mapClass("intermediary", "net/minecraft/unmapped/C_40735137") + ";";
        for (MethodNode m : node.methods) {
            if (!m.name.equals("emitEnergyFrom")) {
                continue;
            }
            int passes = 0;
            LabelNode next = null;
            for (AbstractInsnNode i : m.instructions.toArray()) {
                if (i.getOpcode() == Opcodes.INVOKEINTERFACE && ((MethodInsnNode) i).name.equals("hasNext")
                        && i.getPrevious().getOpcode() == Opcodes.ALOAD) {
                    next = new LabelNode();
                    m.instructions.insertBefore(i.getPrevious(), next);
                }
                if (i.getOpcode() != Opcodes.CHECKCAST || next == null || i.getNext().getOpcode() != Opcodes.ASTORE) {
                    continue;
                }
                String path = ((TypeInsnNode) i).desc;
                if (!path.equals(node.name + "$EnergyPath")) {
                    continue;
                }
                VarInsnNode saved = (VarInsnNode) i.getNext();
                InsnList guard = new InsnList();
                guard.add(new VarInsnNode(Opcodes.ALOAD, 0));
                guard.add(new FieldInsnNode(Opcodes.GETFIELD, node.name, "energySourceToEnergyPathMap", "Ljava/util/Map;"));
                guard.add(new VarInsnNode(Opcodes.ALOAD, 1));
                guard.add(new VarInsnNode(Opcodes.ALOAD, saved.var));
                guard.add(new FieldInsnNode(Opcodes.GETFIELD, path, "target", tile));
                if (passes++ == 0) {
                    guard.add(new InsnNode(Opcodes.ACONST_NULL));
                } else {
                    // An earlier injection can burn a cable between selection and delivery.
                    guard.add(new VarInsnNode(Opcodes.ALOAD, saved.var));
                    guard.add(new FieldInsnNode(Opcodes.GETFIELD, path, "conductors", "Ljava/util/Set;"));
                }
                guard.add(new MethodInsnNode(Opcodes.INVOKESTATIC, ERA + "machines/PowerPaths", "connected",
                        "(Ljava/util/Map;Ljava/lang/Object;" + tile + "Ljava/util/Set;)Z", false));
                guard.add(new JumpInsnNode(Opcodes.IFEQ, next));
                m.instructions.insert(saved, guard);
                next = null;
            }
            return passes == 2;
        }
        return false;
    }
}
