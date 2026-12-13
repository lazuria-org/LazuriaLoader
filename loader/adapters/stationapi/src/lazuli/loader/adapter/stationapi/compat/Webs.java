package lazuli.loader.adapter.stationapi.compat;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.IincInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.AnalyzerException;
import org.objectweb.asm.tree.analysis.Frame;
import org.objectweb.asm.tree.analysis.SourceInterpreter;
import org.objectweb.asm.tree.analysis.SourceValue;

/**
 * A method's local variables as webs: each load joins the stores (and the method's entry, for a
 * parameter) whose value it may read, so a web is one variable whatever slot it sits in. Built from
 * ASM's data-flow analysis of the method; {@link #sameReads} checks that a renumbered method's loads
 * still read exactly the stores they read before.
 */
final class Webs {
    private final AbstractInsnNode[] entry;
    private final Map<AbstractInsnNode, Integer> index = new IdentityHashMap<>();
    private final List<AbstractInsnNode> nodes = new ArrayList<>();
    private final Map<AbstractInsnNode, Set<AbstractInsnNode>> reads;
    private int[] parent;

    private Webs(MethodNode method) {
        entry = new AbstractInsnNode[Math.max(method.maxLocals, parameterSlots(method))];
        for (int i = 0; i < entry.length; i++) {
            entry[i] = new InsnNode(Opcodes.NOP);
        }
        reads = new IdentityHashMap<>();
    }

    static Webs of(String owner, MethodNode method) throws AnalyzerException {
        Webs webs = new Webs(method);
        webs.reads.putAll(webs.analyze(owner, method));
        webs.parent = new int[method.instructions.size() + webs.entry.length];
        for (AbstractInsnNode insn : method.instructions) {
            if (LocalLayout.var(insn) >= 0 && webs.reads.containsKey(insn) || isStore(insn)) {
                webs.node(insn);
            }
        }
        for (Map.Entry<AbstractInsnNode, Set<AbstractInsnNode>> read : webs.reads.entrySet()) {
            for (AbstractInsnNode def : read.getValue()) {
                webs.union(webs.node(read.getKey()), webs.node(def));
            }
        }
        return webs;
    }

    /** For each load and increment reached by the analysis, the stores (or entry values) it may read. */
    private Map<AbstractInsnNode, Set<AbstractInsnNode>> analyze(String owner, MethodNode method)
            throws AnalyzerException {
        Analyzer<SourceValue> analyzer = new Analyzer<>(new SourceInterpreter(Opcodes.ASM9) {
            @Override
            public SourceValue newParameterValue(boolean isInstanceMethod, int local, Type type) {
                return new SourceValue(type.getSize(), entry[local]);
            }
        });
        Frame<SourceValue>[] frames = analyzer.analyze(owner, method);
        Map<AbstractInsnNode, Set<AbstractInsnNode>> out = new IdentityHashMap<>();
        for (int i = 0; i < frames.length; i++) {
            AbstractInsnNode insn = method.instructions.get(i);
            if (frames[i] != null && (isLoad(insn) || insn instanceof IincInsnNode)) {
                Set<AbstractInsnNode> defs = Collections.newSetFromMap(new IdentityHashMap<>());
                defs.addAll(frames[i].getLocal(LocalLayout.var(insn)).insns);
                out.put(insn, defs);
            }
        }
        return out;
    }

    /** Whether every load of the method, analysed again, reads the stores it read when this was built. */
    boolean sameReads(String owner, MethodNode method) {
        try {
            Map<AbstractInsnNode, Set<AbstractInsnNode>> now = analyze(owner, method);
            if (now.size() != reads.size()) {
                return false;
            }
            for (Map.Entry<AbstractInsnNode, Set<AbstractInsnNode>> read : reads.entrySet()) {
                if (!read.getValue().equals(now.get(read.getKey()))) {
                    return false;
                }
            }
            return true;
        } catch (AnalyzerException error) {
            return false;
        }
    }

    /** The loads, stores and increments that belong to a web, in the method's order. */
    List<AbstractInsnNode> vars() {
        List<AbstractInsnNode> out = new ArrayList<>();
        for (AbstractInsnNode node : nodes) {
            if (LocalLayout.var(node) >= 0) {
                out.add(node);
            }
        }
        return out;
    }

    /** The web ids, ascending. */
    Set<Integer> ids() {
        Set<Integer> out = new TreeSet<>();
        for (AbstractInsnNode node : vars()) {
            out.add(web(node));
        }
        return out;
    }

    /** The web an instruction belongs to; -1 when it belongs to none (unreachable code). */
    int web(AbstractInsnNode insn) {
        Integer at = index.get(insn);
        return at == null ? -1 : find(at);
    }

    /** The parameter slot a web starts in (its value is the method's argument there), or null. */
    Integer parameterSlot(int web) {
        for (int slot = 0; slot < entry.length; slot++) {
            if (index.containsKey(entry[slot]) && web(entry[slot]) == web) {
                return slot;
            }
        }
        return null;
    }

    /** The number of slots a web's value takes: 2 for a long or a double. */
    int size(int web) {
        for (AbstractInsnNode node : nodes) {
            int op = node.getOpcode();
            boolean wide = op == Opcodes.LLOAD || op == Opcodes.DLOAD || op == Opcodes.LSTORE || op == Opcodes.DSTORE;
            if (wide && web(node) == web) {
                return 2;
            }
        }
        return 1;
    }

    static int parameterSlots(MethodNode method) {
        return (Type.getArgumentsAndReturnSizes(method.desc) >> 2) - ((method.access & Opcodes.ACC_STATIC) != 0 ? 1 : 0);
    }

    private static boolean isLoad(AbstractInsnNode insn) {
        return insn instanceof VarInsnNode && insn.getOpcode() >= Opcodes.ILOAD && insn.getOpcode() <= Opcodes.ALOAD;
    }

    private static boolean isStore(AbstractInsnNode insn) {
        return insn instanceof VarInsnNode && insn.getOpcode() >= Opcodes.ISTORE && insn.getOpcode() <= Opcodes.ASTORE;
    }

    private int node(AbstractInsnNode insn) {
        Integer at = index.get(insn);
        if (at != null) {
            return at;
        }
        index.put(insn, nodes.size());
        nodes.add(insn);
        parent[nodes.size() - 1] = nodes.size() - 1;
        return nodes.size() - 1;
    }

    private int find(int at) {
        while (parent[at] != at) {
            parent[at] = parent[parent[at]];
            at = parent[at];
        }
        return at;
    }

    private void union(int a, int b) {
        int x = find(a);
        int y = find(b);
        if (x != y) {
            parent[Math.max(x, y)] = Math.min(x, y);
        }
    }
}
