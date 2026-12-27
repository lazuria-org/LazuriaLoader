package lazuria.mods.stationapi.compat.shape;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.IincInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.objectweb.asm.tree.analysis.AnalyzerException;

/**
 * Gives a recompiled method the local variable slots of the game's own method. A jar-mod's copy
 * of a game method was decompiled and compiled again, so its locals sit in other slots, and a
 * mixin that names a local by its slot (StationAPI's {@code @Local(index = 26)}) finds another
 * variable or none. The two methods' instructions are aligned ({@link Alignment}); each variable
 * of the copy (a web of stores and loads, {@link Webs}) takes the slot of the variable its aligned
 * loads and stores use in the original, and a variable the original lacks gets a slot above the
 * original's. The renaming is kept only when every load of the copy still reads the stores it read
 * before; otherwise the method is left as it was.
 */
public final class LocalLayout {
    private LocalLayout() {
    }

    /** Renumbers {@code copy}'s locals to {@code original}'s; whether it changed anything. */
    public static boolean align(String owner, MethodNode original, MethodNode copy) throws AnalyzerException {
        if (copy.instructions.size() == 0 || hasSubroutines(copy) || sameSlots(original, copy)) {
            return false;
        }
        List<AbstractInsnNode> left = Alignment.real(original);
        List<AbstractInsnNode> right = Alignment.real(copy);
        int[] matched = Alignment.match(left, right);
        if (matched == null) {
            return false;
        }
        Webs webs = Webs.of(owner, copy);
        Map<Integer, TreeMap<Integer, Integer>> votes = new HashMap<>();
        for (int i = 0; i < right.size(); i++) {
            int slot = matched[i] < 0 ? -1 : var(left.get(matched[i]));
            if (slot >= 0 && webs.web(right.get(i)) >= 0) {
                votes.computeIfAbsent(webs.web(right.get(i)), w -> new TreeMap<>()).merge(slot, 1, Integer::sum);
            }
        }
        Map<AbstractInsnNode, Integer> before = new IdentityHashMap<>();
        for (AbstractInsnNode insn : webs.vars()) {
            before.put(insn, var(insn));
        }
        int next = Math.max(original.maxLocals, Webs.parameterSlots(copy));
        Map<Integer, Integer> slots = new HashMap<>();
        for (int web : webs.ids()) {
            Integer fixed = webs.parameterSlot(web);
            int slot = fixed != null ? fixed : best(votes.get(web));
            if (slot < 0) {
                slot = next;
                next += webs.size(web);
            }
            slots.put(web, slot);
        }
        int maxLocals = Webs.parameterSlots(copy);
        for (AbstractInsnNode insn : webs.vars()) {
            int slot = slots.get(webs.web(insn));
            setVar(insn, slot);
            maxLocals = Math.max(maxLocals, slot + webs.size(webs.web(insn)));
        }
        int oldMaxLocals = copy.maxLocals;
        copy.maxLocals = Math.max(copy.maxLocals, maxLocals);
        if (!webs.sameReads(owner, copy)) {
            before.forEach(LocalLayout::setVar);
            copy.maxLocals = oldMaxLocals;
            return false;
        }
        copy.localVariables = null;
        copy.visibleLocalVariableAnnotations = null;
        copy.invisibleLocalVariableAnnotations = null;
        return true;
    }

    /** The slot with the most votes, the lowest on a tie; -1 with none. */
    private static int best(TreeMap<Integer, Integer> votes) {
        int best = -1;
        int count = 0;
        if (votes != null) {
            for (Map.Entry<Integer, Integer> vote : votes.entrySet()) {
                if (vote.getValue() > count) {
                    best = vote.getKey();
                    count = vote.getValue();
                }
            }
        }
        return best;
    }

    /** Whether the two methods load and store the same slots in the same order already. */
    private static boolean sameSlots(MethodNode original, MethodNode copy) {
        List<Integer> a = slotOrder(original);
        return a.equals(slotOrder(copy));
    }

    private static List<Integer> slotOrder(MethodNode method) {
        List<Integer> out = new ArrayList<>();
        for (AbstractInsnNode insn : method.instructions) {
            if (var(insn) >= 0) {
                out.add(insn.getOpcode() * 65536 + var(insn));
            }
        }
        return out;
    }

    private static boolean hasSubroutines(MethodNode method) {
        for (AbstractInsnNode insn : method.instructions) {
            if (insn.getOpcode() == Opcodes.JSR || insn.getOpcode() == Opcodes.RET) {
                return true;
            }
        }
        return false;
    }

    /** The slot a load, store or increment names; -1 for other instructions. */
    static int var(AbstractInsnNode insn) {
        if (insn instanceof VarInsnNode) {
            return ((VarInsnNode) insn).var;
        }
        return insn instanceof IincInsnNode ? ((IincInsnNode) insn).var : -1;
    }

    private static void setVar(AbstractInsnNode insn, int slot) {
        if (insn instanceof VarInsnNode) {
            ((VarInsnNode) insn).var = slot;
        } else {
            ((IincInsnNode) insn).var = slot;
        }
    }
}
