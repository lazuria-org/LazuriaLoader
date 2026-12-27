package lazuria.mods.bridge125.translate;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * 1.2.5-only constants of a game class both versions share ({@code Block.VINE},
 * {@code Item.BLAZE_ROD}), translated from the player's 1.2.5 JAR. 1.2.5's static initialiser builds
 * such a constant in one straight run of instructions ending in its {@code PUTSTATIC}; a holder
 * class, still in 1.2.5 names, runs that same run once in its {@code get()} and keeps the result.
 * The bridge then translates the holder like any 1.2.5 class, and a mod's read of the constant
 * becomes a call of {@code get()}. An array literal ({@code Facing.offsetsXForSide}) is such a run.
 * A constant built any other way (a branch, a local, a store into another static array) has no
 * holder and stays refused.
 */
final class Content125 {
    /** The 1.2.5-space name prefix of a holder; the rest is {@code <owner>$<field>}. */
    static final String PREFIX = "Lazuria125Content$";
    /** Told of each constant the first time it is built, in the game's runtime names. */
    static final String CREATED = Api125.ROOT + "era/Vanilla";
    /**
     * The holder's field that keeps the built constant, public as 1.2.5's constants are: a mod's reflection over the
     * game class finds it at the constant's place ({@code api/fml/common/PrivateFields}), and a value it sets there
     * is what reads of the constant answer from then on (Dragon Mounts swaps the dragon egg block so).
     */
    static final String BUILT = "built";

    private Content125() {
    }

    static String holder(String owner, String field) {
        return PREFIX + owner + "$" + field;
    }

    /** The holder of {@code owner.field} out of the 1.2.5 class's bytes, or {@code null} when it has none. */
    static byte[] build(String owner, byte[] owner125, String field) {
        ClassNode node = new ClassNode();
        new ClassReader(owner125).accept(node, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        for (MethodNode method : node.methods) {
            if (method.name.equals("<clinit>")) {
                List<AbstractInsnNode> run = new ArrayList<>();
                for (AbstractInsnNode insn = method.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                    if (insn.getOpcode() == Opcodes.PUTSTATIC) {
                        FieldInsnNode put = (FieldInsnNode) insn;
                        if (put.owner.equals(owner) && put.name.equals(field)) {
                            return straight(run) && (put.desc.startsWith("L") || put.desc.startsWith("["))
                                    ? write(holder(owner, field), run, put.desc) : null;
                        }
                        run.clear();
                    } else if (insn.getOpcode() >= 0) {
                        run.add(insn);
                    }
                }
            }
        }
        return null;
    }

    /**
     * One statement that only builds a value: no branch, local, field store or throw, and array stores
     * only into the array it builds (an array literal: no array read from a static field).
     */
    private static boolean straight(List<AbstractInsnNode> run) {
        boolean stores = false;
        boolean shared = false;
        for (AbstractInsnNode insn : run) {
            int type = insn.getType();
            int op = insn.getOpcode();
            if (type == AbstractInsnNode.JUMP_INSN || type == AbstractInsnNode.TABLESWITCH_INSN
                    || type == AbstractInsnNode.LOOKUPSWITCH_INSN || type == AbstractInsnNode.VAR_INSN
                    || type == AbstractInsnNode.IINC_INSN || op == Opcodes.ATHROW || op == Opcodes.PUTFIELD) {
                return false;
            }
            stores |= op >= Opcodes.IASTORE && op <= Opcodes.SASTORE;
            shared |= op == Opcodes.GETSTATIC && ((FieldInsnNode) insn).desc.startsWith("[");
        }
        return !run.isEmpty() && !(stores && shared);
    }

    private static byte[] write(String name, List<AbstractInsnNode> run, String desc) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V1_5, Opcodes.ACC_PUBLIC | Opcodes.ACC_FINAL | Opcodes.ACC_SUPER, name, null,
                "java/lang/Object", null);
        writer.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, BUILT, desc, null, null).visitEnd();
        MethodVisitor get = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "get", "()" + desc, null,
                null);
        get.visitCode();
        Label build = new Label();
        get.visitFieldInsn(Opcodes.GETSTATIC, name, BUILT, desc);
        get.visitJumpInsn(Opcodes.IFNULL, build);
        get.visitFieldInsn(Opcodes.GETSTATIC, name, BUILT, desc);
        get.visitInsn(Opcodes.ARETURN);
        get.visitLabel(build);
        AbstractInsnNode first = run.get(0);
        AbstractInsnNode last = run.get(run.size() - 1);
        if (run.size() == 5 && first.getOpcode() == Opcodes.NEW && last.getOpcode() == Opcodes.INVOKESPECIAL
                && ((org.objectweb.asm.tree.MethodInsnNode) last).desc.equals("(Ljava/lang/String;I)V")
                && run.get(2).getType() == AbstractInsnNode.LDC_INSN) {
            // an enum constant 1.2.5 adds to a shared enum (a sleep result): its constructor is private to the
            // enum, so the bridge builds the constant through the JVM's own accessor (Vanilla.enumConstant)
            String type = ((org.objectweb.asm.tree.TypeInsnNode) first).desc;
            get.visitLdcInsn(org.objectweb.asm.Type.getObjectType(type));
            run.get(2).clone(Collections.emptyMap()).accept(get);
            run.get(3).clone(Collections.emptyMap()).accept(get);
            get.visitMethodInsn(Opcodes.INVOKESTATIC, CREATED, "enumConstant",
                    "(Ljava/lang/Class;Ljava/lang/String;I)Ljava/lang/Object;", false);
            get.visitTypeInsn(Opcodes.CHECKCAST, type);
        } else {
            for (AbstractInsnNode insn : run) {
                insn.clone(Collections.emptyMap()).accept(get);
            }
        }
        get.visitInsn(Opcodes.DUP);
        get.visitFieldInsn(Opcodes.PUTSTATIC, name, BUILT, desc);
        get.visitInsn(Opcodes.DUP);
        get.visitMethodInsn(Opcodes.INVOKESTATIC, CREATED, "created", "(Ljava/lang/Object;)V", false);
        get.visitInsn(Opcodes.ARETURN);
        get.visitMaxs(0, 0);
        get.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }
}
