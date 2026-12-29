package lazuria.mods.patches.weapon;

import lazuria.api.AdapterContext;
import lazuria.mods.patches.HostedMod;
import lazuria.mods.patches.PersonalFields;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** A weapon reloads in a particular inventory slot even while another player fires the same kind. */
public final class WeaponPatch extends HostedMod implements Opcodes {
    private static final String SHA = "418f8ef64417c76ffaf318252b1bb13a7a2168424ce77902c3722fe9ce326b03";

    @Override
    public String id() {
        return "mod-patch.weapon-stacks";
    }

    @Override
    public void configure(AdapterContext context) {
        patch(context, SHA, WeaponPatch::separate, "ItemMusket", "ItemCrossbow", "ItemBlowgun",
                "ItemDynamite", "ItemFlail", "EntityFlail");
    }

    static boolean separate(ClassNode node) {
        if (node.name.equals("EntityFlail")) {
            for (FieldNode f : node.fields) {
                if (f.name.equals("itemStackFlail")) {
                    return returning(node, f);
                }
            }
            return false;
        }
        for (MethodNode m : node.methods) {
            if (m.name.equals("cycleReloadProgress") || m.name.equals("setThrown")) {
                m.desc = withStack(m.desc);
                // A full stack map lists every argument. A relative one inherits the new argument.
                for (AbstractInsnNode i : m.instructions) {
                    if (i instanceof FrameNode) {
                        FrameNode frame = (FrameNode) i;
                        if (frame.type == F_FULL || frame.type == F_NEW) {
                            frame.local.add("java/lang/Object");
                        }
                    }
                }
            }
            for (AbstractInsnNode i : m.instructions.toArray()) {
                if (i instanceof MethodInsnNode && ((MethodInsnNode) i).name.equals("cycleReloadProgress")) {
                    MethodInsnNode cycle = (MethodInsnNode) i;
                    m.instructions.insertBefore(i, new VarInsnNode(ALOAD, 1));
                    cycle.desc = withStack(cycle.desc);
                }
            }
        }
        return PersonalFields.split(node, (owner, field) -> owner.equals(node.name)
                && field.matches("reloadProgress|reloadDone|entityPlayer|itemStack|primed|fuse|ep|is|wo|ball|flailThrown"),
                (m, code) -> {
                    int slot = m.name.equals("cycleReloadProgress") ? 3 : m.name.equals("setThrown") ? 2 : 1;
                    // The unused no-argument icon query has no stack. Keep its default.
                    code.add(new VarInsnNode(ALOAD, m.name.equals("getThrown") ? 0 : slot));
                });
    }

    /** An airborne flail returns on a world tick, outside any player's action. */
    private static boolean returning(ClassNode node, FieldNode stack) {
        boolean found = false;
        for (MethodNode m : node.methods) {
            for (AbstractInsnNode i : m.instructions.toArray()) {
                if (i instanceof MethodInsnNode && ((MethodInsnNode) i).name.equals("setThrown")) {
                    MethodInsnNode end = (MethodInsnNode) i;
                    m.instructions.insertBefore(i, new VarInsnNode(ALOAD, 0));
                    m.instructions.insertBefore(i, new FieldInsnNode(GETFIELD, node.name, stack.name, stack.desc));
                    end.desc = withStack(end.desc);
                    found = true;
                }
            }
        }
        return found;
    }

    private static String withStack(String desc) {
        return desc.replace(")V", "Ljava/lang/Object;)V");
    }
}
