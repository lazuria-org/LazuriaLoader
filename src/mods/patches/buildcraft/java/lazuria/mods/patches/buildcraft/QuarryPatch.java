package lazuria.mods.patches.buildcraft;

import lazuria.api.AdapterContext;
import lazuria.api.Mappings;
import lazuria.core.Hooks;
import lazuria.mods.patches.InventoryPatch;
import lazuria.multiplayer.plugins.PluginRuntime;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** The reviewed factory delivers drops before clearing the cell. Decide next to its own dig predicate. */
public final class QuarryPatch extends InventoryPatch implements Opcodes {
    private static final String SELF = "lazuria/mods/patches/buildcraft/QuarryPatch";

    public String id() { return "mod-patch.quarry-permission"; }

    public void configure(AdapterContext context) {
        if (context.environment().property("host.mode", "off").equals("dedicated")
                && PluginRuntime.installed(context.environment().gameDir())) {
            install(context, WorkbenchPatch.FACTORY, "buildcraft/factory/TileQuarry", QuarryPatch::protect);
        }
    }

    public static boolean allowed(boolean possible, Object tile, int x, int y, int z) {
        return possible && Boolean.TRUE.equals(Hooks.fire("guard.harvest", tile, x, y, z).result());
    }

    public static void finished() {
        Hooks.fire("guard.harvest-end");
    }

    static boolean protect(ClassNode node, Mappings names) {
        for (MethodNode method : node.methods) {
            if (!method.name.equals("positionReached") || method.maxLocals < 6) continue;
            int guards = 0;
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (insn.getOpcode() == RETURN) {
                    method.instructions.insertBefore(insn, new MethodInsnNode(INVOKESTATIC, SELF, "finished", "()V", false));
                }
                if (!(insn instanceof MethodInsnNode)) continue;
                MethodInsnNode call = (MethodInsnNode) insn;
                if (!call.owner.equals(node.name) || !call.name.equals("canDig") || !call.desc.equals("(I)Z")) continue;
                InsnList test = new InsnList();
                test.add(new VarInsnNode(ALOAD, 0));
                for (int slot = 2; slot <= 4; slot++) test.add(new VarInsnNode(ILOAD, slot));
                test.add(new MethodInsnNode(INVOKESTATIC, SELF, "allowed", "(ZLjava/lang/Object;III)Z", false));
                method.instructions.insert(call, test);
                guards++;
            }
            if (guards == 1) return true;
        }
        throw new IllegalStateException("Quarry protection cannot locate the reviewed dig predicate.");
    }
}
