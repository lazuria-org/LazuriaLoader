package lazuria.mods.stationapi.compat.worlds;

import java.util.ArrayList;
import java.util.List;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.AnalyzerException;
import org.objectweb.asm.tree.analysis.BasicInterpreter;
import org.objectweb.asm.tree.analysis.BasicValue;
import org.objectweb.asm.tree.analysis.Frame;

/**
 * A jar-mod's World that picks the saved dimension's provider its own way (Shockah's Dimension API, in
 * a classic pack: {@code DimensionBase.getDimByNumber(number).getWorldProvider()}), given the game's choice
 * back in front of its own, so both owners decide by the rule {@link DimensionOwners} keeps
 * (docs/resolver/worlds.md, "Dimensions"). StationAPI's mixins find the game's test of the saved number
 * against the Nether's and the Nether's number in the provider lookup, and make them "a dimension
 * StationAPI's registry holds" and that dimension's number; the provider they give stands only for a
 * dimension a StationAPI mod registered, and the copy's own choice runs for every other number. The
 * copy's read of the number goes through a method of its own, out of the reach of StationAPI's redirect.
 */
public final class DimensionChoice {
    static final String WORLD = "net/minecraft/unmapped/C_64041439";
    private static final String PROPERTIES = "net/minecraft/unmapped/C_64676926";
    private static final String DIMENSION = "net/minecraft/unmapped/C_90532916";
    private static final String CONSTRUCTOR = "(Lnet/minecraft/unmapped/C_08489468;Ljava/lang/String;JL" + DIMENSION
            + ";)V";
    private static final String NUMBER = "m_49268608";
    private static final String BY_NUMBER = "m_09825512";
    private static final String FIELD = "f_00524883";
    private static final String READ = "lazuria$dimensionNumber";
    private static final String OWNERS = DimensionOwners.class.getName().replace('.', '/');

    private DimensionChoice() {
    }

    /** Puts the game's choice in front of the copy's; false when the copy has it or its shape is not known. */
    public static boolean patch(ClassNode copy) throws AnalyzerException {
        if (!copy.name.equals(WORLD)) {
            return false;
        }
        MethodNode constructor = null;
        for (MethodNode method : copy.methods) {
            constructor = method.name.equals("<init>") && method.desc.equals(CONSTRUCTOR) ? method : constructor;
        }
        if (constructor == null) {
            return false;
        }
        List<MethodInsnNode> reads = new ArrayList<>();
        int minusOnes = 0;
        for (AbstractInsnNode insn : constructor.instructions) {
            if (insn instanceof MethodInsnNode && ((MethodInsnNode) insn).owner.equals(PROPERTIES)
                    && ((MethodInsnNode) insn).name.equals(NUMBER)) {
                reads.add((MethodInsnNode) insn);
            } else if (reads.isEmpty() && minusOne(insn)) {
                minusOnes++;
            }
        }
        if (reads.size() != 1 || minusOnes != 0 || minusOne(next(reads.get(0)))) {
            return false;
        }
        MethodInsnNode read = reads.get(0);
        FieldInsnNode put = null;
        for (AbstractInsnNode insn = read; insn != null && put == null; insn = insn.getNext()) {
            put = insn.getOpcode() == Opcodes.PUTFIELD && ((FieldInsnNode) insn).name.equals(FIELD)
                    ? (FieldInsnNode) insn : null;
        }
        Frame<BasicValue>[] frames = new Analyzer<>(new BasicInterpreter()).analyze(copy.name, constructor);
        if (put == null || put.getNext() == null || depth(frames, constructor, read) != 1
                || depth(frames, constructor, put.getNext()) != 0) {
            return false;
        }
        int properties = constructor.maxLocals;
        int provider = properties + 1;
        constructor.maxLocals += 2;
        LabelNode after = new LabelNode();
        LabelNode none = new LabelNode();
        LabelNode own = new LabelNode();
        InsnList game = new InsnList();
        game.add(new InsnNode(Opcodes.DUP));
        game.add(new VarInsnNode(Opcodes.ASTORE, properties));
        game.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, PROPERTIES, NUMBER, "()I", false));
        game.add(new InsnNode(Opcodes.ICONST_M1));
        game.add(new JumpInsnNode(Opcodes.IF_ICMPNE, own));
        game.add(new InsnNode(Opcodes.ICONST_M1));
        game.add(new MethodInsnNode(Opcodes.INVOKESTATIC, DIMENSION, BY_NUMBER, "(I)L" + DIMENSION + ";", false));
        game.add(new VarInsnNode(Opcodes.ALOAD, properties));
        game.add(new MethodInsnNode(Opcodes.INVOKESTATIC, WORLD, READ, "(L" + PROPERTIES + ";)I", false));
        game.add(new MethodInsnNode(Opcodes.INVOKESTATIC, OWNERS, "station", "(Ljava/lang/Object;I)Ljava/lang/Object;",
                false));
        game.add(new InsnNode(Opcodes.DUP));
        game.add(new JumpInsnNode(Opcodes.IFNULL, none));
        game.add(new TypeInsnNode(Opcodes.CHECKCAST, DIMENSION));
        game.add(new VarInsnNode(Opcodes.ASTORE, provider));
        game.add(new VarInsnNode(Opcodes.ALOAD, 0));
        game.add(new VarInsnNode(Opcodes.ALOAD, provider));
        game.add(new FieldInsnNode(Opcodes.PUTFIELD, WORLD, FIELD, "L" + DIMENSION + ";"));
        game.add(new JumpInsnNode(Opcodes.GOTO, after));
        game.add(none);
        game.add(new InsnNode(Opcodes.POP));
        game.add(own);
        game.add(new VarInsnNode(Opcodes.ALOAD, properties));
        game.add(new MethodInsnNode(Opcodes.INVOKESTATIC, WORLD, READ, "(L" + PROPERTIES + ";)I", false));
        constructor.instructions.insert(put, after);
        constructor.instructions.insert(read, game);
        constructor.instructions.remove(read);
        constructor.maxStack = Math.max(constructor.maxStack, 3);
        MethodNode number = new MethodNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC | Opcodes.ACC_SYNTHETIC, READ,
                "(L" + PROPERTIES + ";)I", null, null);
        number.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        number.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, PROPERTIES, NUMBER, "()I", false));
        number.instructions.add(new InsnNode(Opcodes.IRETURN));
        number.maxLocals = 1;
        number.maxStack = 1;
        copy.methods.add(number);
        return true;
    }

    private static boolean minusOne(AbstractInsnNode insn) {
        return insn != null && (insn.getOpcode() == Opcodes.ICONST_M1
                || insn instanceof IntInsnNode && insn.getOpcode() != Opcodes.NEWARRAY && ((IntInsnNode) insn).operand == -1
                || insn instanceof LdcInsnNode && Integer.valueOf(-1).equals(((LdcInsnNode) insn).cst));
    }

    private static AbstractInsnNode next(AbstractInsnNode insn) {
        AbstractInsnNode next = insn.getNext();
        while (next != null && next.getOpcode() < 0) {
            next = next.getNext();
        }
        return next;
    }

    private static int depth(Frame<BasicValue>[] frames, MethodNode method, AbstractInsnNode insn) {
        Frame<BasicValue> frame = frames[method.instructions.indexOf(insn)];
        return frame == null ? -1 : frame.getStackSize();
    }
}
