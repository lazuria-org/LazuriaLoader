package lazuli.loader.adapter.bridge125;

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
 * becomes a call of {@code get()}. A constant built any other way (a branch, a local, an array
 * store) has no holder and stays refused.
 */
final class Content125 {
    /** The 1.2.5-space name prefix of a holder; the rest is {@code <owner>$<field>}. */
    static final String PREFIX = "Lazuli125Content$";
    /** Told of each constant the first time it is built, in the game's runtime names. */
    static final String CREATED = Era125Names.API_ROOT + "era/Vanilla";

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
                            return straight(run) && put.desc.startsWith("L") ? write(holder(owner, field), run,
                                    put.desc) : null;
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

    /** One statement that only builds a value: no branch, local, array or field store, or throw. */
    private static boolean straight(List<AbstractInsnNode> run) {
        for (AbstractInsnNode insn : run) {
            int type = insn.getType();
            int op = insn.getOpcode();
            if (type == AbstractInsnNode.JUMP_INSN || type == AbstractInsnNode.TABLESWITCH_INSN
                    || type == AbstractInsnNode.LOOKUPSWITCH_INSN || type == AbstractInsnNode.VAR_INSN
                    || type == AbstractInsnNode.IINC_INSN || op == Opcodes.ATHROW || op == Opcodes.PUTFIELD
                    || op >= Opcodes.IASTORE && op <= Opcodes.SASTORE) {
                return false;
            }
        }
        return !run.isEmpty();
    }

    private static byte[] write(String name, List<AbstractInsnNode> run, String desc) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V1_5, Opcodes.ACC_PUBLIC | Opcodes.ACC_FINAL | Opcodes.ACC_SUPER, name, null,
                "java/lang/Object", null);
        writer.visitField(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC, "built", desc, null, null).visitEnd();
        MethodVisitor get = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "get", "()" + desc, null,
                null);
        get.visitCode();
        Label build = new Label();
        get.visitFieldInsn(Opcodes.GETSTATIC, name, "built", desc);
        get.visitJumpInsn(Opcodes.IFNULL, build);
        get.visitFieldInsn(Opcodes.GETSTATIC, name, "built", desc);
        get.visitInsn(Opcodes.ARETURN);
        get.visitLabel(build);
        for (AbstractInsnNode insn : run) {
            insn.clone(Collections.emptyMap()).accept(get);
        }
        get.visitInsn(Opcodes.DUP);
        get.visitFieldInsn(Opcodes.PUTSTATIC, name, "built", desc);
        get.visitInsn(Opcodes.DUP);
        get.visitMethodInsn(Opcodes.INVOKESTATIC, CREATED, "created", "(Ljava/lang/Object;)V", false);
        get.visitInsn(Opcodes.ARETURN);
        get.visitMaxs(0, 0);
        get.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }
}
