package lazuria.mods.stationapi.compat.shape;

import java.util.HashMap;
import java.util.Map;
import org.objectweb.asm.ConstantDynamic;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.analysis.AnalyzerException;

/**
 * A jar-mod's copy of a game class, given the class-file shape of the game's own class before Mixin
 * reads it: the game's class version, without stack map frames (the game's classes have none, and
 * Mixin counts frames as instructions when it shifts an injection point), and each method that has
 * a counterpart in the game's class renumbered to the game's local slots ({@link LocalLayout}) and,
 * where the game's method names no locals, without the copy's local names: Mixin then names each
 * local by its slot ({@code var3}) as it does in the game's method, where a mixin looks for that
 * name. The code itself is unchanged. A copy compiled for Java 7 or later takes the shape too unless its code
 * needs that version (a dynamic call or constant, a static or special call of an interface method):
 * then its frames are required and it keeps its shape. The node must have been read without frames.
 */
public final class ClassShape {
    private ClassShape() {
    }

    /** Mixin may have raised the class version. A copy still in Beta's shape cannot take a compressed frame. */
    public static void frame(ClassNode node, InsnList code, FrameNode frame) {
        if ((node.version & 0xffff) >= Opcodes.V1_6) {
            code.add(frame);
        }
    }

    /** Whether the copy can take the game's shape: Java 6 or earlier, or code that runs as Java 6. */
    public static boolean reshapes(ClassNode copy) {
        if ((copy.version & 0xFFFF) <= Opcodes.V1_6) {
            return true;
        }
        for (MethodNode method : copy.methods) {
            for (AbstractInsnNode insn : method.instructions) {
                if (insn instanceof InvokeDynamicInsnNode || insn instanceof LdcInsnNode
                        && (((LdcInsnNode) insn).cst instanceof Handle || ((LdcInsnNode) insn).cst instanceof ConstantDynamic
                        || ((LdcInsnNode) insn).cst instanceof Type && ((Type) ((LdcInsnNode) insn).cst).getSort() == Type.METHOD)
                        || insn instanceof MethodInsnNode && ((MethodInsnNode) insn).itf
                        && insn.getOpcode() != Opcodes.INVOKEINTERFACE) {
                    return false;
                }
            }
        }
        return true;
    }

    /** Reshapes the copy in place; returns the methods it renumbered, space-separated. */
    public static String reshape(ClassNode copy, ClassNode game) {
        copy.version = Math.min(copy.version, Math.max(game.version, Opcodes.V1_5));
        Map<String, MethodNode> originals = new HashMap<>();
        for (MethodNode method : game.methods) {
            originals.put(method.name + method.desc, method);
        }
        StringBuilder aligned = new StringBuilder();
        for (MethodNode method : copy.methods) {
            MethodNode counterpart = originals.get(method.name + method.desc);
            if (counterpart == null || counterpart.instructions.size() == 0) {
                continue;
            }
            if (counterpart.localVariables == null || counterpart.localVariables.isEmpty()) {
                method.localVariables = null;
            }
            try {
                closer(copy.name, counterpart, method);
                if (LocalLayout.align(copy.name, counterpart, method)) {
                    aligned.append(aligned.length() == 0 ? "" : " ").append(method.name).append(method.desc);
                }
            } catch (AnalyzerException error) {
                continue;
            }
        }
        return aligned.toString();
    }

    /** Applies {@link IntLocals} when it brings the copy's instructions closer to the original's. */
    private static void closer(String owner, MethodNode original, MethodNode copy) throws AnalyzerException {
        MethodNode trial = new MethodNode(Opcodes.ASM9, copy.access, copy.name, copy.desc, copy.signature,
                copy.exceptions.toArray(new String[0]));
        copy.accept(trial);
        if (!IntLocals.apply(owner, trial)) {
            return;
        }
        java.util.List<org.objectweb.asm.tree.AbstractInsnNode> left = Alignment.real(original);
        int[] before = Alignment.match(left, Alignment.real(copy));
        int[] after = Alignment.match(left, Alignment.real(trial));
        if (before != null && after != null && matched(after) > matched(before)) {
            copy.instructions = trial.instructions;
            copy.tryCatchBlocks = trial.tryCatchBlocks;
            copy.localVariables = trial.localVariables;
            copy.maxStack = trial.maxStack;
        }
    }

    private static int matched(int[] pairs) {
        int count = 0;
        for (int pair : pairs) {
            count += pair >= 0 ? 1 : 0;
        }
        return count;
    }
}
