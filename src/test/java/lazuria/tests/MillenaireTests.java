package lazuria.tests;

import lazuria.mods.patches.millenaire.MillenaireHeightPatch;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/** Millenaire's own faults the loader mends. */
public final class MillenaireTests {
    private MillenaireTests() {
    }

    /** A count in a byte up to the lower of a height and 127 ends for the highest ground too, and is unchanged below. */
    public static void testACountOfHeightsEnds() throws Exception {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC, "MLWorldInfo", null, "java/lang/Object", null);
        MethodVisitor m = w.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "updateChunk", "(II)I", null, null);
        Label loop = new Label();
        Label end = new Label();
        m.visitCode(); // (from, top): counts bytes from..min(top, 127), at most 1000 of them
        m.visitVarInsn(Opcodes.ILOAD, 1);
        m.visitIntInsn(Opcodes.BIPUSH, 127);
        m.visitMethodInsn(Opcodes.INVOKESTATIC, "java/lang/Math", "min", "(II)I", false);
        m.visitVarInsn(Opcodes.ISTORE, 1);
        m.visitInsn(Opcodes.ICONST_0);
        m.visitVarInsn(Opcodes.ISTORE, 2);
        m.visitLabel(loop);
        m.visitVarInsn(Opcodes.ILOAD, 0);
        m.visitVarInsn(Opcodes.ILOAD, 1);
        m.visitJumpInsn(Opcodes.IF_ICMPGT, end);
        m.visitVarInsn(Opcodes.ILOAD, 2);
        m.visitIntInsn(Opcodes.SIPUSH, 1000);
        m.visitJumpInsn(Opcodes.IF_ICMPGE, end);
        m.visitVarInsn(Opcodes.ILOAD, 0);
        m.visitInsn(Opcodes.ICONST_1);
        m.visitInsn(Opcodes.IADD);
        m.visitInsn(Opcodes.I2B);
        m.visitVarInsn(Opcodes.ISTORE, 0);
        m.visitIincInsn(2, 1);
        m.visitJumpInsn(Opcodes.GOTO, loop);
        m.visitLabel(end);
        m.visitVarInsn(Opcodes.ILOAD, 2);
        m.visitInsn(Opcodes.IRETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();
        w.visitEnd();
        byte[] mod = w.toByteArray();
        counts(mod, 80, 130, 1000);
        byte[] patched = MillenaireHeightPatch.patch(mod);
        counts(patched, 80, 130, 47);
        counts(patched, 40, 90, 51);
        if (MillenaireHeightPatch.patch(new ClassWriter(0) {
            byte[] empty() {
                visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC, "MLWorldInfo", null, "java/lang/Object", null);
                return toByteArray();
            }
        }.empty()) != null) {
            throw new AssertionError("a class without the count is left alone");
        }
    }

    private static void counts(byte[] mod, int from, int top, int expected) throws Exception {
        Object counted = new ClassLoader(null) {
            Class<?> type() {
                return defineClass("MLWorldInfo", mod, 0, mod.length);
            }
        }.type().getMethod("updateChunk", int.class, int.class).invoke(null, from, top);
        if ((Integer) counted != expected) {
            throw new AssertionError("from " + from + " to " + top + ": " + counted + " heights, not " + expected);
        }
    }
}
