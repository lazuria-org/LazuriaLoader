package lazuria.mods.stationapi.compat.shape;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.objectweb.asm.tree.analysis.AnalyzerException;

/**
 * Undoes a decompiler's folding of an int local into a double one. Where the game stored an int
 * ({@code int v = id & 240}) and converted it at each use ({@code (double) v}, {@code (double) (v + 16)}),
 * a recompiled copy may store the converted double once ({@code double v = id & 240}, {@code v + 16.0}),
 * so the game's int store and its constant are gone and a mixin that changes them finds nothing. A
 * double local whose every store converts an int becomes that int, converted at each load; a
 * {@code (double) v + c} on such a local, masked to a non-negative bound so the int sum cannot
 * overflow, becomes {@code (double) (v + c)}. Both are exact.
 */
public final class IntLocals {
    private IntLocals() {
    }

    /** Rewrites the method in place; whether it changed. */
    public static boolean apply(String owner, MethodNode method) throws AnalyzerException {
        method.maxStack += 2;
        Webs webs = Webs.of(owner, method);
        Map<Integer, List<AbstractInsnNode>> byWeb = new HashMap<>();
        for (AbstractInsnNode insn : webs.vars()) {
            byWeb.computeIfAbsent(webs.web(insn), w -> new ArrayList<>()).add(insn);
        }
        boolean changed = false;
        for (Map.Entry<Integer, List<AbstractInsnNode>> web : byWeb.entrySet()) {
            if (webs.parameterSlot(web.getKey()) == null && convertedInt(web.getValue())) {
                for (AbstractInsnNode insn : web.getValue()) {
                    VarInsnNode var = (VarInsnNode) insn;
                    if (var.getOpcode() == Opcodes.DSTORE) {
                        method.instructions.remove(previous(var));
                        var.setOpcode(Opcodes.ISTORE);
                    } else {
                        var.setOpcode(Opcodes.ILOAD);
                        method.instructions.insert(var, new InsnNode(Opcodes.I2D));
                    }
                }
                changed = true;
            }
        }
        return foldSums(owner, method) | changed;
    }

    private static boolean convertedInt(List<AbstractInsnNode> web) {
        boolean stored = false;
        for (AbstractInsnNode insn : web) {
            if (insn.getOpcode() == Opcodes.DSTORE) {
                AbstractInsnNode before = previous(insn);
                if (before == null || before.getOpcode() != Opcodes.I2D) {
                    return false;
                }
                stored = true;
            } else if (insn.getOpcode() != Opcodes.DLOAD) {
                return false;
            }
        }
        return stored;
    }

    /** {@code iload v; i2d; ldc c; dadd} with v masked to [0, m] and int c, |c| < 2^16: {@code (double) (v + c)}. */
    private static boolean foldSums(String owner, MethodNode method) throws AnalyzerException {
        Webs webs = Webs.of(owner, method);
        boolean changed = false;
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            AbstractInsnNode convert = next(insn);
            AbstractInsnNode constant = next(convert);
            AbstractInsnNode add = next(constant);
            if (insn.getOpcode() != Opcodes.ILOAD || convert == null || convert.getOpcode() != Opcodes.I2D
                    || !(constant instanceof LdcInsnNode) || add == null || add.getOpcode() != Opcodes.DADD
                    || !(((LdcInsnNode) constant).cst instanceof Double) || !masked(webs, insn)) {
                continue;
            }
            double value = (Double) ((LdcInsnNode) constant).cst;
            if (value != Math.rint(value) || Math.abs(value) >= 1 << 15) {
                continue;
            }
            int sum = (int) value;
            InsnNode iadd = new InsnNode(Opcodes.IADD);
            method.instructions.remove(convert);
            method.instructions.set(constant, new IntInsnNode(sum == (byte) sum ? Opcodes.BIPUSH : Opcodes.SIPUSH, sum));
            method.instructions.set(add, iadd);
            method.instructions.insert(iadd, new InsnNode(Opcodes.I2D));
            changed = true;
        }
        return changed;
    }

    /** Whether every store of the load's web stores {@code x & m} with a constant m >= 0. */
    private static boolean masked(Webs webs, AbstractInsnNode load) {
        int web = webs.web(load);
        if (web < 0 || webs.parameterSlot(web) != null) {
            return false;
        }
        for (AbstractInsnNode insn : webs.vars()) {
            if (webs.web(insn) != web || insn.getOpcode() == Opcodes.ILOAD) {
                continue;
            }
            AbstractInsnNode and = previous(insn);
            AbstractInsnNode mask = and == null ? null : previous(and);
            if (insn.getOpcode() != Opcodes.ISTORE || and == null || and.getOpcode() != Opcodes.IAND
                    || !nonNegative(mask)) {
                return false;
            }
        }
        return true;
    }

    private static boolean nonNegative(AbstractInsnNode insn) {
        if (insn instanceof IntInsnNode && insn.getOpcode() != Opcodes.NEWARRAY) {
            return ((IntInsnNode) insn).operand >= 0;
        }
        if (insn instanceof LdcInsnNode && ((LdcInsnNode) insn).cst instanceof Integer) {
            return (Integer) ((LdcInsnNode) insn).cst >= 0;
        }
        return insn != null && insn.getOpcode() >= Opcodes.ICONST_0 && insn.getOpcode() <= Opcodes.ICONST_5;
    }

    /** The instruction right before, inside one expression: null when a label or line number is between. */
    private static AbstractInsnNode previous(AbstractInsnNode insn) {
        AbstractInsnNode at = insn.getPrevious();
        return at == null || at.getOpcode() < 0 ? null : at;
    }

    private static AbstractInsnNode next(AbstractInsnNode insn) {
        AbstractInsnNode at = insn == null ? null : insn.getNext();
        return at == null || at.getOpcode() < 0 ? null : at;
    }
}
