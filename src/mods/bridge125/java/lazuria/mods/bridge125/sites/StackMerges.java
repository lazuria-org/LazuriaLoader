package lazuria.mods.bridge125.sites;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import lazuria.api.ClassTransform;
import lazuria.api.Mappings;
import lazuria.mods.bridge125.translate.Era125Members;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Keeps a stack's 1.2.5 tag where Beta puts stacks together, as a {@code PATCH} of the player's inventory and of the
 * menus, registered only while 1.2.5 mods are installed. Beta picks an item up into a new stack of its id, count and
 * damage: a bee picked off the ground had no genes any more. The new stack gets the tag, as 1.2.5 copies it; and two
 * stacks whose ids Beta compares before it adds one to the other must have the same tag too, as in 1.2.5
 * ({@code ItemStacks.mergeable}).
 */
public final class StackMerges implements ClassTransform {
    private static final String U = "net/minecraft/unmapped/";
    private final String inventory;
    private final String menu;
    private final String stack;
    private final String idField;

    public StackMerges(Mappings m) {
        inventory = m.mapClass("intermediary", U + "C_87542771");
        menu = m.mapClass("intermediary", U + "C_46053237");
        stack = m.mapClass("intermediary", U + "C_88708284");
        idField = m.mapField("intermediary", U + "C_88708284", "f_59294634", "I");
    }

    public Set<String> targets() {
        return new HashSet<>(Arrays.asList(inventory, menu));
    }

    @Override
    public byte[] transform(String name, byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        int compares = 0;
        int made = 0;
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                compares += compared(method.instructions, insn) ? 1 : 0;
                made += name.equals(inventory) && picked(method, insn) ? 1 : 0;
            }
        }
        if (compares == 0 || name.equals(inventory) && made == 0) {
            System.out.println("[lazuria-loader] a pack's own " + name + " puts stacks together in a way not known here: a"
                    + " 1.2.5 item's data may be lost there"); // a pack must start all the same
        }
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        return writer.toByteArray();
    }

    /** {@code a.id == b.id}, {@code b} a local, becomes {@code ItemStacks.mergeable(a, b)}. */
    private boolean compared(InsnList code, AbstractInsnNode first) {
        AbstractInsnNode load = first.getNext();
        AbstractInsnNode second = load == null ? null : load.getNext();
        AbstractInsnNode jump = second == null ? null : second.getNext();
        if (!id(first) || !(load instanceof VarInsnNode) || load.getOpcode() != Opcodes.ALOAD || !id(second)
                || !(jump instanceof JumpInsnNode) || jump.getOpcode() != Opcodes.IF_ICMPNE) {
            return false;
        }
        code.set(second, new MethodInsnNode(Opcodes.INVOKESTATIC, Era125Members.HELPERS + "ItemStacks", "mergeable",
                "(L" + stack + ";L" + stack + ";)Z", false));
        code.set(jump, new JumpInsnNode(Opcodes.IFEQ, ((JumpInsnNode) jump).label));
        code.remove(first);
        return true;
    }

    /** A read of a stack's id. */
    private boolean id(AbstractInsnNode insn) {
        return insn instanceof FieldInsnNode && insn.getOpcode() == Opcodes.GETFIELD
                && ((FieldInsnNode) insn).owner.equals(stack) && ((FieldInsnNode) insn).name.equals(idField);
    }

    /**
     * The stack made of the picked one's numbers ({@code new ItemStack(id, 0, damage)}, with a fourth value in a classic
     * Forge's inventory) gets its tag.
     */
    private boolean picked(MethodNode method, AbstractInsnNode insn) {
        if (insn.getOpcode() != Opcodes.INVOKESPECIAL || !((MethodInsnNode) insn).owner.equals(stack)
                || !((MethodInsnNode) insn).desc.startsWith("(III") || !method.desc.equals("(L" + stack + ";)I")) {
            return false;
        }
        InsnList tagged = new InsnList();
        tagged.add(new VarInsnNode(Opcodes.ALOAD, 1));
        tagged.add(new MethodInsnNode(Opcodes.INVOKESTATIC, Era125Members.HELPERS + "ItemStacks", "copied",
                "(L" + stack + ";L" + stack + ";)L" + stack + ";", false));
        method.instructions.insert(insn, tagged);
        return true;
    }
}
