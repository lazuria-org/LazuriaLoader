package lazuria.mods.stationapi.compat.recipes;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * The furnace's output count in the game's form. The game adds one to the output stack when it cooks an item;
 * a jar-mod furnace in Forge's form adds the result's count ({@code output.count += result.count}). StationAPI's
 * furnace mixin makes the game's one the result's count, by the first constant one of the method and the
 * result it reads at the first count read. On the jar-mod's copy that constant is the input's decrement, read
 * before the result was ever seen when the output slot was empty, and the furnace stopped on a null result.
 * The copy's {@code + result.count} becomes the game's {@code + 1}, which StationAPI makes the result's count
 * again: the same sum, with StationAPI's constant where it looks for it.
 */
public final class FurnaceCounts {
    public static final String FURNACE = "net/minecraft/unmapped/C_53504297";
    private static final String SMELT = "m_33368128";
    private static final String STACK = "net/minecraft/unmapped/C_88708284";
    private static final String COUNT = "f_60602012";
    private static final String MANAGER = "net/minecraft/unmapped/C_13858042";
    private static final String RESULT = "m_22042144";

    private FurnaceCounts() {
    }

    /** Rewrites the copy's output count sum; returns 1 when it did, 0 when the copy has the game's form. */
    public static int patch(ClassNode copy, ClassNode game) {
        if (!copy.name.equals(FURNACE) || !addsOne(method(game))) {
            return 0;
        }
        MethodNode smelt = method(copy);
        int result = smelt == null ? -1 : resultLocal(smelt);
        if (result < 0) {
            return 0;
        }
        for (AbstractInsnNode insn : smelt.instructions.toArray()) {
            AbstractInsnNode read = insn.getNext();
            AbstractInsnNode add = read == null ? null : read.getNext();
            if (insn.getOpcode() == Opcodes.ALOAD && ((VarInsnNode) insn).var == result && isCount(read)
                    && add != null && add.getOpcode() == Opcodes.IADD && isCount(insn.getPrevious())) {
                smelt.instructions.insertBefore(insn, new InsnNode(Opcodes.ICONST_1));
                smelt.instructions.remove(read);
                smelt.instructions.remove(insn);
                return 1;
            }
        }
        return 0;
    }

    private static MethodNode method(ClassNode node) {
        for (MethodNode method : node.methods) {
            if (method.name.equals(SMELT) && method.desc.equals("()V")) {
                return method;
            }
        }
        return null;
    }

    /** Whether the game's smelt adds one to a count: {@code count, 1, +}. */
    private static boolean addsOne(MethodNode method) {
        if (method == null) {
            return false;
        }
        for (AbstractInsnNode insn = method.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            AbstractInsnNode add = insn.getNext() == null ? null : insn.getNext().getNext();
            if (isCount(insn) && add != null && insn.getNext().getOpcode() == Opcodes.ICONST_1
                    && add.getOpcode() == Opcodes.IADD) {
                return true;
            }
        }
        return false;
    }

    /** The local the copy keeps the smelting result in: the store after the manager's result call. */
    private static int resultLocal(MethodNode method) {
        for (AbstractInsnNode insn = method.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            if (insn instanceof MethodInsnNode && ((MethodInsnNode) insn).owner.equals(MANAGER)
                    && ((MethodInsnNode) insn).name.equals(RESULT) && insn.getNext() != null
                    && insn.getNext().getOpcode() == Opcodes.ASTORE) {
                return ((VarInsnNode) insn.getNext()).var;
            }
        }
        return -1;
    }

    private static boolean isCount(AbstractInsnNode insn) {
        return insn != null && insn.getOpcode() == Opcodes.GETFIELD && ((FieldInsnNode) insn).owner.equals(STACK)
                && ((FieldInsnNode) insn).name.equals(COUNT);
    }
}
