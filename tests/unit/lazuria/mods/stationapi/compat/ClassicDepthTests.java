package lazuria.mods.stationapi.compat;

import lazuria.mods.stationapi.compat.blocks.ClassicDepth;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/** A classic mod's scan that wraps its byte height under the chunk stops with Beta's exception. */
public final class ClassicDepthTests {
    private static final String CHUNK = "net/minecraft/unmapped/C_14917579";

    private ClassicDepthTests() {
    }

    /** Millenaire's loop, {@code for (byte y = from; y <= 127; y++)}, over a chunk that answers air everywhere. */
    public static void testAClassicReadUnderTheChunkStopsAsOnBeta() throws Exception {
        byte[] scan = scan();
        byte[] patched = ClassicDepth.patch(scan);
        if (patched == null || ClassicDepth.patch(chunk()) != null) {
            throw new AssertionError("the mod's reads were not found, or a class without any was patched");
        }
        final byte[] chunk = chunk();
        ClassLoader loader = new ClassLoader(ClassicDepthTests.class.getClassLoader()) {
            @Override
            protected Class<?> findClass(String name) throws ClassNotFoundException {
                byte[] bytes = name.equals("Scan") ? patched : (
                        name.equals(CHUNK.replace('/', '.')) ? chunk : null);
                if (bytes == null) {
                    throw new ClassNotFoundException(name);
                }
                return defineClass(name, bytes, 0, bytes.length);
            }
        };
        Object air = loader.loadClass(CHUNK.replace('/', '.')).getDeclaredConstructor().newInstance();
        java.lang.reflect.Method run = loader.loadClass("Scan").getMethod("run", air.getClass(), int.class);
        try {
            run.invoke(null, air, 100);
        } catch (java.lang.reflect.InvocationTargetException error) {
            if (!(error.getCause() instanceof ArrayIndexOutOfBoundsException)) {
                throw error;
            }
            return;
        }
        throw new AssertionError("the scan went on under the chunk");
    }

    /** {@code for (byte y = from, n = 0; y <= 127 && n < 1000; y++, n++) chunk.getBlockId(3, y, 5);} */
    private static byte[] scan() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V1_5, Opcodes.ACC_PUBLIC, "Scan", null, "java/lang/Object", null);
        MethodVisitor code = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "run", "(L" + CHUNK + ";I)V",
                null, null);
        Label top = new Label();
        Label end = new Label();
        code.visitInsn(Opcodes.ICONST_0);
        code.visitVarInsn(Opcodes.ISTORE, 2);
        code.visitLabel(top);
        code.visitVarInsn(Opcodes.ILOAD, 1);
        code.visitIntInsn(Opcodes.BIPUSH, 127);
        code.visitJumpInsn(Opcodes.IF_ICMPGT, end);
        code.visitVarInsn(Opcodes.ILOAD, 2);
        code.visitIntInsn(Opcodes.SIPUSH, 1000);
        code.visitJumpInsn(Opcodes.IF_ICMPGE, end);
        code.visitVarInsn(Opcodes.ALOAD, 0);
        code.visitInsn(Opcodes.ICONST_3);
        code.visitVarInsn(Opcodes.ILOAD, 1);
        code.visitInsn(Opcodes.ICONST_5);
        code.visitMethodInsn(Opcodes.INVOKEVIRTUAL, CHUNK, "m_55540380", "(III)I", false);
        code.visitInsn(Opcodes.POP);
        code.visitVarInsn(Opcodes.ILOAD, 1);
        code.visitInsn(Opcodes.ICONST_1);
        code.visitInsn(Opcodes.IADD);
        code.visitInsn(Opcodes.I2B);
        code.visitVarInsn(Opcodes.ISTORE, 1);
        code.visitIincInsn(2, 1);
        code.visitJumpInsn(Opcodes.GOTO, top);
        code.visitLabel(end);
        code.visitInsn(Opcodes.RETURN);
        code.visitMaxs(0, 0);
        code.visitEnd();
        return writer.toByteArray();
    }

    /** A chunk as StationAPI's: air at any height. */
    private static byte[] chunk() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V1_5, Opcodes.ACC_PUBLIC, CHUNK, null, "java/lang/Object", null);
        MethodVisitor init = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        init.visitInsn(Opcodes.RETURN);
        init.visitMaxs(0, 0);
        MethodVisitor read = writer.visitMethod(Opcodes.ACC_PUBLIC, "m_55540380", "(III)I", null, null);
        read.visitInsn(Opcodes.ICONST_0);
        read.visitInsn(Opcodes.IRETURN);
        read.visitMaxs(0, 0);
        return writer.toByteArray();
    }
}
