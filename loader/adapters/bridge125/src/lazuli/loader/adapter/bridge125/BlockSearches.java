package lazuli.loader.adapter.bridge125;

import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * A 1.2.5 mod's own search for a free block id (CodeChickenCore's {@code getFreeBlockID}, RedPower's
 * {@code Config.getBlockID}) walks the block table up to or down from 255, where 1.2.5 kept its blocks. With
 * several ecosystems the numbers below 256 are full, and such a search found none. Rule {@code ids.era125-search}
 * (loader/docs/RESOLVER.md, "Ids"): in a mod method that reads the block table and bounds a loop by 255 (the
 * constant compared with, or stored as, the loop's index), the bound becomes the bridge's {@code Ids.searchTop}
 * and each read of the table its {@code Ids.searchTable}: the wide table's top, where a number whose item slot is
 * held reads as taken. Rewritten in 1.2.5 names, before the class is renamed; only with several ecosystems.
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
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (bound(insn)) {
                method.instructions.insert(insn, new MethodInsnNode(Opcodes.INVOKESTATIC, IDS, "searchTop", "(I)I",
                        false));
            } else if (table(insn)) {
                method.instructions.set(insn, new MethodInsnNode(Opcodes.INVOKESTATIC, IDS, "searchTable",
                        "()" + TABLE_DESC, false));
            }
        }
    }

    private static boolean table(AbstractInsnNode insn) {
        return insn.getOpcode() == Opcodes.GETSTATIC && ((FieldInsnNode) insn).owner.equals(TABLE_OWNER)
                && ((FieldInsnNode) insn).name.equals(TABLE) && ((FieldInsnNode) insn).desc.equals(TABLE_DESC);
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
