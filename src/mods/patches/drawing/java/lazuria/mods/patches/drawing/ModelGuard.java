package lazuria.mods.patches.drawing;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/** Puts the drawing of one thing in a dispatcher behind {@link ModelFaultsPatch}. */
final class ModelGuard {
    static final String OWN = "lazuria$model";
    private static final String FAULTS = "lazuria/mods/patches/drawing/ModelFaultsPatch";
    private static final String OBJECT = "Ljava/lang/Object;";

    private ModelGuard() {
    }

    /** The class with the method guarded, or null when it has none by that name. */
    static byte[] guard(byte[] bytes, String draws, String desc, int thing) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        MethodNode own = null;
        for (MethodNode method : node.methods) {
            own = method.name.equals(draws) && method.desc.equals(desc) ? method : own;
        }
        if (own == null || (own.access & (Opcodes.ACC_STATIC | Opcodes.ACC_ABSTRACT)) != 0) {
            return null;
        }
        MethodVisitor guard = node.visitMethod(own.access, draws, desc, null, null);
        own.name = OWN;
        own.access = own.access & ~(Opcodes.ACC_PUBLIC | Opcodes.ACC_PROTECTED) | Opcodes.ACC_PRIVATE;
        write(guard, node, desc, thing);
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        return writer.toByteArray();
    }

    /**
     * {@code before = before(this, thing); if (before == null) return; try { model(...); } catch (Throwable t) {
     * failed(before, this, thing, t); return; } drawn();}
     */
    private static void write(MethodVisitor m, ClassNode node, String desc, int thing) {
        boolean frames = (node.version & 0xFFFF) >= Opcodes.V1_6;
        int before = Type.getArgumentsAndReturnSizes(desc) >> 2;
        Label from = new Label();
        Label to = new Label();
        Label caught = new Label();
        m.visitCode();
        m.visitTryCatchBlock(from, to, caught, "java/lang/Throwable");
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitVarInsn(Opcodes.ALOAD, thing);
        m.visitMethodInsn(Opcodes.INVOKESTATIC, FAULTS, "before", "(" + OBJECT + OBJECT + ")" + OBJECT, false);
        m.visitVarInsn(Opcodes.ASTORE, before);
        m.visitVarInsn(Opcodes.ALOAD, before);
        m.visitJumpInsn(Opcodes.IFNONNULL, from);
        m.visitInsn(Opcodes.RETURN);
        m.visitLabel(from);
        if (frames) {
            m.visitFrame(Opcodes.F_APPEND, 1, new Object[] {"java/lang/Object"}, 0, null);
        }
        int local = 0;
        m.visitVarInsn(Opcodes.ALOAD, local++);
        for (Type type : Type.getArgumentTypes(desc)) {
            m.visitVarInsn(type.getOpcode(Opcodes.ILOAD), local);
            local += type.getSize();
        }
        m.visitMethodInsn(Opcodes.INVOKESPECIAL, node.name, OWN, desc, false);
        m.visitLabel(to);
        m.visitMethodInsn(Opcodes.INVOKESTATIC, FAULTS, "drawn", "()V", false);
        m.visitInsn(Opcodes.RETURN);
        m.visitLabel(caught);
        if (frames) {
            m.visitFrame(Opcodes.F_SAME1, 0, null, 1, new Object[] {"java/lang/Throwable"});
        }
        m.visitVarInsn(Opcodes.ASTORE, before + 1);
        m.visitVarInsn(Opcodes.ALOAD, before);
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitVarInsn(Opcodes.ALOAD, thing);
        m.visitVarInsn(Opcodes.ALOAD, before + 1);
        m.visitMethodInsn(Opcodes.INVOKESTATIC, FAULTS, "failed", "(" + OBJECT + OBJECT + OBJECT + "Ljava/lang/Throwable;)V",
                false);
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();
    }
}
