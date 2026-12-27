package lazuria.mods.wideids;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** Puts {@link WideNumbers} where the client's classes count or carry a block by one byte. */
final class NumberTransforms {
    private static final String NUMBERS = "lazuria/mods/wideids/WideNumbers";

    private NumberTransforms() {
    }

    /**
     * A block broken by a player: {@code id + metadata * 256} becomes {@link WideNumbers#broken}; so does a pack's
     * {@code id + metadata * 65536}, its own room for wide ids, so a number reads the same from every sender.
     */
    static byte[] breaks(byte[] bytes) {
        return rewrite(bytes, (code, insn) -> {
            AbstractInsnNode times = insn.getNext();
            AbstractInsnNode plus = times == null ? null : times.getNext();
            if (!pushes(insn, 256) && !pushes(insn, 65536) || plus == null || times.getOpcode() != Opcodes.IMUL || plus.getOpcode() != Opcodes.IADD) {
                return false;
            }
            code.remove(times);
            code.remove(plus);
            code.set(insn, call("broken", "(II)I"));
            return true;
        });
    }

    /**
     * The break event shown: {@code number & 255} and {@code number >> 8 & 255} become {@link WideNumbers}' reads, as
     * do a pack's {@code number & 65535} and {@code number >> 16 & 255}. What a pack calls to turn a server's number
     * into its own ({@code number = own(world, number)}) goes: no number is in its own form any more.
     */
    static byte[] broken(byte[] bytes) {
        return rewrite(bytes, (code, insn) -> {
            AbstractInsnNode mask = insn.getNext();
            AbstractInsnNode before = insn.getPrevious();
            if (insn.getOpcode() == Opcodes.INVOKESTATIC && ((MethodInsnNode) insn).desc.matches("\\(L[^;]+;I\\)I")
                    && mask != null && mask.getOpcode() == Opcodes.ISTORE && before.getOpcode() == Opcodes.ILOAD
                    && ((VarInsnNode) mask).var == ((VarInsnNode) before).var) {
                code.insertBefore(insn, new org.objectweb.asm.tree.InsnNode(Opcodes.SWAP));
                code.set(insn, new org.objectweb.asm.tree.InsnNode(Opcodes.POP));
                return true;
            }
            if (!pushes(insn, 255) && !pushes(insn, 65535) || mask == null || mask.getOpcode() != Opcodes.IAND || before == null) {
                return false;
            }
            boolean high = before.getOpcode() == Opcodes.ISHR;
            if (high) {
                code.remove(before.getPrevious());
                code.remove(before);
            }
            code.remove(mask);
            code.set(insn, call(high ? "brokenMetadata" : "brokenBlock", "(I)I"));
            return true;
        }, (method) -> method.desc.endsWith(";IIIII)V"));
    }

    /** A map's tally: the block counted ({@code tally[id]++}) goes through {@link WideNumbers#onMap}. */
    static byte[] map(byte[] bytes) {
        return rewrite(bytes, (code, insn) -> {
            AbstractInsnNode id = insn.getPrevious();
            AbstractInsnNode one = insn.getNext() == null ? null : insn.getNext().getNext();
            if (insn.getOpcode() != Opcodes.DUP2 || id.getOpcode() != Opcodes.ILOAD || one == null
                    || one.getOpcode() != Opcodes.ICONST_1) {
                return false;
            }
            code.insert(id, call("onMap", "(I)I"));
            return true;
        });
    }

    /** An item taken for a block by {@code number < 256}: the test becomes {@link WideNumbers#ofBlock}. */
    static byte[] items(byte[] bytes) {
        return rewrite(bytes, (code, insn) -> {
            if (!pushes(insn, 256) || insn.getNext().getOpcode() != Opcodes.IF_ICMPGE) {
                return false;
            }
            code.set(insn.getNext(), new JumpInsnNode(Opcodes.IFEQ, ((JumpInsnNode) insn.getNext()).label));
            code.set(insn, call("ofBlock", "(I)Z"));
            return true;
        });
    }

    /**
     * A chunk's bytes read for a block ({@code chunk.blocks[index] & 255}): the read becomes {@link WideStorage#at}, which
     * adds the high byte. In the world's random tick, and in the chunk's own heights ({@code methods}).
     */
    static byte[] reads(byte[] bytes, String chunk, String blocks, java.util.Set<String> methods) {
        return rewrite(bytes, (code, insn) -> {
            AbstractInsnNode mask = insn.getNext();
            if (insn.getOpcode() != Opcodes.BALOAD || !pushes(mask, 255) || mask.getNext().getOpcode() != Opcodes.IAND) {
                return false;
            }
            AbstractInsnNode field = insn;
            while (field != null && !(field.getOpcode() == Opcodes.GETFIELD && ((FieldInsnNode) field).desc.equals("[B"))) {
                field = field.getPrevious();
            }
            if (field == null || !((FieldInsnNode) field).owner.equals(chunk) || !((FieldInsnNode) field).name.equals(blocks)
                    || field.getPrevious().getOpcode() != Opcodes.ALOAD) {
                return false;
            }
            code.remove(mask.getNext());
            code.set(mask, new MethodInsnNode(Opcodes.INVOKESTATIC, WideTransforms.STORAGE, "at", "([BILjava/lang/Object;)I", false));
            code.set(insn, new VarInsnNode(Opcodes.ALOAD, ((VarInsnNode) field.getPrevious()).var)); // the chunk they are of
            return true;
        }, method -> methods.contains(method.name + method.desc));
    }

    private interface Site {
        /** Rewrites the site {@code insn} starts, or answers false when it is none. */
        boolean at(InsnList code, AbstractInsnNode insn);
    }

    private static byte[] rewrite(byte[] bytes, Site site) {
        return rewrite(bytes, site, method -> true);
    }

    /** {@code null} when the class holds no such site: another mod's copy, wide already or its own. */
    private static byte[] rewrite(byte[] bytes, Site site, java.util.function.Predicate<MethodNode> methods) {
        ClassNode node = WideTransforms.read(bytes);
        int changed = 0;
        for (MethodNode method : node.methods) {
            int before = changed;
            for (AbstractInsnNode insn : methods.test(method) ? method.instructions.toArray() : new AbstractInsnNode[0]) {
                changed += insn.getPrevious() != null && insn.getNext() != null && site.at(method.instructions, insn) ? 1 : 0;
            }
            method.maxStack += changed > before ? 1 : 0; // the chunk beside its bytes
        }
        return changed == 0 ? null : WideTransforms.write(node);
    }

    private static boolean pushes(AbstractInsnNode insn, int value) {
        return insn.getOpcode() == Opcodes.SIPUSH && ((IntInsnNode) insn).operand == value
                || insn instanceof LdcInsnNode && Integer.valueOf(value).equals(((LdcInsnNode) insn).cst);
    }

    private static MethodInsnNode call(String name, String desc) {
        return new MethodInsnNode(Opcodes.INVOKESTATIC, NUMBERS, name, desc, false);
    }
}
