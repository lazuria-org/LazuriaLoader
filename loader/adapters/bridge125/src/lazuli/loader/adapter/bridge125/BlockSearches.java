package lazuli.loader.adapter.bridge125;

import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * A 1.2.5 mod's own search for a free block id (CodeChickenCore's {@code getFreeBlockID}, RedPower's
 * {@code Config.getBlockID}) walks the block table up to or down from 255, where 1.2.5 kept its blocks. With
 * several ecosystems the numbers below 256 are full, and such a search found none. Rule {@code ids.era125-search}
 * (loader/docs/RESOLVER.md, "Ids"): in a mod method that reads the block table and bounds a loop by 255 (the
 * constant compared with, or stored as, the loop's index), the bound becomes the bridge's {@code Ids.searchTop}
 * and each read of the table its {@code Ids.searchTable}: the wide table's top, where a number whose item slot is
 * held reads as taken; a read at another local (the mod's configured number) keeps the game's table. Rewritten in
 * 1.2.5 names, before the class is renamed; only with several ecosystems.
 */
final class BlockSearches extends ClassVisitor {
    private static final String TABLE_OWNER = "pb";
    private static final String TABLE = "m";
    private static final String TABLE_DESC = "[Lpb;";
    private static final String IDS = Api125.ROOT + "Ids";
    private static final int TOP = 255;

    BlockSearches(ClassVisitor next) {
        super(Opcodes.ASM9, next);
    }

    /** Whether several ecosystems share the game: alone, a mod's search is left as it is. */
    static boolean shared() {
        return System.getProperty("lazuli.loader.resolve.ids") != null;
    }

    @Override
    public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
        MethodVisitor out = super.visitMethod(access, name, desc, signature, exceptions);
        return new MethodNode(Opcodes.ASM9, access, name, desc, signature, exceptions) {
            @Override
            public void visitEnd() {
                widenSearch(this);
                accept(out);
            }
        };
    }

    /** Rewrites the method when it reads the block table and bounds a loop by 255. */
    private static void widenSearch(MethodNode method) {
        boolean reads = false;
        boolean bounded = false;
        for (AbstractInsnNode insn : method.instructions) {
            reads |= table(insn);
            bounded |= bound(insn);
        }
        if (!reads || !bounded) {
            return;
        }
        java.util.Set<Integer> index = new java.util.HashSet<>();
        for (AbstractInsnNode insn : method.instructions) {
            if (bound(insn)) {
                index.add(indexOf(insn));
            }
        }
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (bound(insn)) {
                method.instructions.insert(insn, new MethodInsnNode(Opcodes.INVOKESTATIC, IDS, "searchTop", "(I)I",
                        false));
            } else if (table(insn) && (index.contains(-1) || index.contains(loadedIndex(insn)))) {
                method.instructions.set(insn, new MethodInsnNode(Opcodes.INVOKESTATIC, IDS, "searchTable",
                        "()" + TABLE_DESC, false));
            }
        }
    }

    private static boolean table(AbstractInsnNode insn) {
        return insn.getOpcode() == Opcodes.GETSTATIC && ((FieldInsnNode) insn).owner.equals(TABLE_OWNER)
                && ((FieldInsnNode) insn).name.equals(TABLE) && ((FieldInsnNode) insn).desc.equals(TABLE_DESC);
    }

    /**
     * The loop index a bound belongs to: the local it is stored in, or the one loaded right before the compare;
     * -1 when neither shows. A read of the table at another local (the mod's configured number, checked before
     * its search: RedPower's {@code getBlockID}) keeps the game's table.
     */
    private static int indexOf(AbstractInsnNode bound) {
        AbstractInsnNode next = real(bound.getNext(), true);
        if (next != null && next.getOpcode() == Opcodes.ISTORE) {
            return ((VarInsnNode) next).var;
        }
        AbstractInsnNode before = real(bound.getPrevious(), false);
        return before != null && before.getOpcode() == Opcodes.ILOAD ? ((VarInsnNode) before).var : -1;
    }

    /** The local a table read is indexed by, or -2 when the read is not followed by a local's load. */
    private static int loadedIndex(AbstractInsnNode read) {
        AbstractInsnNode next = real(read.getNext(), true);
        return next != null && next.getOpcode() == Opcodes.ILOAD ? ((VarInsnNode) next).var : -2;
    }

    /** The first instruction from {@code insn} on (or back) that is not a label, line number or frame. */
    private static AbstractInsnNode real(AbstractInsnNode insn, boolean forward) {
        while (insn != null && insn.getOpcode() < 0) {
            insn = forward ? insn.getNext() : insn.getPrevious();
        }
        return insn;
    }

    /** 255 compared with a loop index or stored as one. */
    private static boolean bound(AbstractInsnNode insn) {
        if (insn.getOpcode() != Opcodes.SIPUSH || ((IntInsnNode) insn).operand != TOP) {
            return false;
        }
        AbstractInsnNode next = insn.getNext();
        while (next != null && next.getOpcode() < 0) {
            next = next.getNext();
        }
        int op = next == null ? -1 : next.getOpcode();
        return op == Opcodes.ISTORE || op >= Opcodes.IF_ICMPEQ && op <= Opcodes.IF_ICMPLE;
    }
}
