package lazuria.mods.patches.forestry;

import lazuria.api.AdapterContext;
import lazuria.api.Mappings;
import lazuria.mods.patches.HostedMod;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** Forestry's clearance checks use a constant even when the world ends below the tree's crown. */
public final class TreeHeightPatch extends HostedMod implements Opcodes {
    private static final String SHA = "945d9bf8fae160b7d6fa67c360de6281b45d951ed8fc4e68c7db14bb42ddb712";
    private static final String PROXY = "forestry/core/ProxyBase";

    @Override
    public String id() {
        return "mod-patch.tree-height";
    }

    @Override
    public void configure(AdapterContext context) {
        inWorld(context, SHA, 1, n -> height(n, context.mappings()), PROXY, "era125/" + PROXY);
    }

    static boolean height(ClassNode node, Mappings names) {
        for (MethodNode m : node.methods) {
            if (m.name.equals("getWorldHeigth") && (m.access & ACC_STATIC) != 0
                    && m.desc.equals(names.mapDescriptor("official", "(Lfd;)I"))) {
                for (AbstractInsnNode i : m.instructions) {
                    if (i.getOpcode() == SIPUSH && ((IntInsnNode) i).operand == 256 && i.getNext().getOpcode() == IRETURN) {
                        InsnList world = new InsnList();
                        world.add(new VarInsnNode(ALOAD, 0));
                        world.add(new MethodInsnNode(INVOKESTATIC, "lazuria/mods/bridge125/api/era/Lights", "height",
                                names.mapDescriptor("official", "(Lxp;)I"), false));
                        m.instructions.insertBefore(i, world);
                        m.instructions.remove(i);
                        return true;
                    }
                }
            }
        }
        return false;
    }
}
