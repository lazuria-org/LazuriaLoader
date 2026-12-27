package lazuria.mods.stationapi.compat.shape;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.IincInsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;

/**
 * The longest common subsequence of two methods' instructions, compared without their local slots
 * (a load is its opcode, a call its owner, name and descriptor). A recompiled game method keeps the
 * original's instructions in order, with the jar-mod's additions between them, so the matched pairs
 * show which local of the copy is which local of the original.
 */
public final class Alignment {
    /** The largest table compared (cells); bigger methods are left as they are. */
    private static final long MAX_CELLS = 16L << 20;

    private Alignment() {
    }

    /** The method's instructions without labels, line numbers and frames. */
    public static List<AbstractInsnNode> real(MethodNode method) {
        List<AbstractInsnNode> out = new ArrayList<>();
        for (AbstractInsnNode insn : method.instructions) {
            if (insn.getOpcode() >= 0) {
                out.add(insn);
            }
        }
        return out;
    }

    /**
     * For each instruction of {@code right}, the index of the {@code left} instruction it is matched
     * with, or -1; null when the methods are too large to compare.
     */
    public static int[] match(List<AbstractInsnNode> left, List<AbstractInsnNode> right) {
        int n = left.size();
        int m = right.size();
        if ((long) (n + 1) * (m + 1) > MAX_CELLS) {
            return null;
        }
        String[] a = tokens(left);
        String[] b = tokens(right);
        char[] lengths = new char[(n + 1) * (m + 1)];
        for (int i = n - 1; i >= 0; i--) {
            for (int j = m - 1; j >= 0; j--) {
                int at = i * (m + 1) + j;
                lengths[at] = a[i].equals(b[j]) ? (char) (lengths[at + m + 2] + 1)
                        : (char) Math.max(lengths[at + m + 1], lengths[at + 1]);
            }
        }
        int[] out = new int[m];
        Arrays.fill(out, -1);
        int i = 0;
        int j = 0;
        while (i < n && j < m) {
            int at = i * (m + 1) + j;
            if (a[i].equals(b[j])) {
                out[j++] = i++;
            } else if (lengths[at + m + 1] >= lengths[at + 1]) {
                i++;
            } else {
                j++;
            }
        }
        return out;
    }

    private static String[] tokens(List<AbstractInsnNode> insns) {
        String[] out = new String[insns.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = token(insns.get(i));
        }
        return out;
    }

    private static String token(AbstractInsnNode insn) {
        String op = Integer.toString(insn.getOpcode());
        if (insn instanceof MethodInsnNode) {
            MethodInsnNode call = (MethodInsnNode) insn;
            return op + " " + call.owner + "." + call.name + call.desc;
        }
        if (insn instanceof FieldInsnNode) {
            FieldInsnNode field = (FieldInsnNode) insn;
            return op + " " + field.owner + "." + field.name + ":" + field.desc;
        }
        if (insn instanceof TypeInsnNode) {
            return op + " " + ((TypeInsnNode) insn).desc;
        }
        if (insn instanceof LdcInsnNode) {
            Object constant = ((LdcInsnNode) insn).cst;
            return op + " " + constant.getClass().getSimpleName() + " " + constant;
        }
        if (insn instanceof IntInsnNode) {
            return op + " " + ((IntInsnNode) insn).operand;
        }
        if (insn instanceof IincInsnNode) {
            return op + " " + ((IincInsnNode) insn).incr;
        }
        return op;
    }
}
