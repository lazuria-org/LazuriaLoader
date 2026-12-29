package lazuria.mods.patches.buildcraft;

import lazuria.api.AdapterContext;
import lazuria.api.Mappings;
import lazuria.mods.patches.HostedMod;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/** A filler must give an item a player whose world is the one it asks the item to change. */
public final class BuilderWorldPatch extends HostedMod implements Opcodes {
    private static final String SHA = "37baebd2a66fa06c387401dc2582975ddc9bce02d1a6688d21988e346f164e9c";
    private static final String API = "buildcraft/api/BuildCraftAPI";

    @Override
    public String id() {
        return "mod-patch.builder-world";
    }

    @Override
    public void configure(AdapterContext context) {
        inWorld(context, SHA, 1, n -> player(n, context.mappings()), API, "era125/" + API);
    }

    /** Keep the mod's factory and its reuse within a world. Never move a player away from a live dimension. */
    static boolean player(ClassNode node, Mappings names) {
        for (MethodNode m : node.methods) {
            if (!m.name.equals("getBuildCraftPlayer") || (m.access & ACC_STATIC) == 0
                    || !m.desc.equals(names.mapDescriptor("official", "(Lfd;)Lgs;"))) {
                continue;
            }
            for (AbstractInsnNode i : m.instructions) {
                if (i.getOpcode() != GETSTATIC || !((FieldInsnNode) i).name.equals("buildCraftPlayer")) {
                    continue;
                }
                AbstractInsnNode branch = i.getNext();
                // On a host the player cache asks about the read before the factory tests it.
                if (branch.getOpcode() == LDC && branch.getNext() instanceof MethodInsnNode) {
                    MethodInsnNode call = (MethodInsnNode) branch.getNext();
                    if (call.owner.equals("lazuria/multiplayer/modcode/PlayerCache") && call.name.equals("read")
                            && call.getNext().getOpcode() == CHECKCAST) {
                        branch = call.getNext().getNext();
                    }
                }
                if (branch.getOpcode() != IFNONNULL) {
                    continue;
                }
                JumpInsnNode reuse = (JumpInsnNode) branch;
                LabelNode create = new LabelNode();
                InsnList check = new InsnList();
                check.add(new JumpInsnNode(IFNULL, create));
                check.add(i.clone(null));
                check.add(new FieldInsnNode(GETFIELD, names.mapClass("official", "sn"),
                        names.mapField("official", "sn", "aI", "Lfd;"), names.mapDescriptor("official", "Lfd;")));
                check.add(new VarInsnNode(ALOAD, 0));
                check.add(new JumpInsnNode(IF_ACMPEQ, reuse.label));
                check.add(create);
                if ((node.version & 0xffff) >= V1_6) {
                    check.add(new FrameNode(F_SAME, 0, null, 0, null));
                }
                m.instructions.insertBefore(reuse, check);
                m.instructions.remove(reuse);
                return true;
            }
        }
        return false;
    }
}
