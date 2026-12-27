package lazuli.loader.core.mapping;

import java.util.Arrays;
import java.util.List;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/** Forge 1.0.x's {@code (Integer[]) list.toArray()} on a JDK whose {@code toArray()} answers {@code Object[]}. */
public final class ArrayCastsTests {
    private ArrayCastsTests() {
    }

    public static void testAListCastToATypedArrayGetsThatType() throws Exception {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC, "ArrayCaster", null, "java/lang/Object", null);
        MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "first",
                "(Ljava/util/List;)Ljava/lang/Integer;", null, null);
        method.visitCode();
        method.visitVarInsn(Opcodes.ALOAD, 0);
        method.visitMethodInsn(Opcodes.INVOKEINTERFACE, "java/util/List", "toArray", "()[Ljava/lang/Object;", true);
        method.visitTypeInsn(Opcodes.CHECKCAST, "[Ljava/lang/Integer;");
        method.visitInsn(Opcodes.ICONST_0);
        method.visitInsn(Opcodes.AALOAD);
        method.visitInsn(Opcodes.ARETURN);
        method.visitMaxs(0, 0);
        method.visitEnd();
        byte[] bytes = writer.toByteArray();
        byte[] cast = ArrayCasts.transform(bytes);
        check(cast != null, "the cast was not rewritten");
        check(ArrayCasts.transform(cast) == null, "a rewritten cast was rewritten again");
        Class<?> type = new ClassLoader(ArrayCastsTests.class.getClassLoader()) {
            Class<?> define() {
                return defineClass("ArrayCaster", cast, 0, cast.length);
            }
        }.define();
        List<Integer> list = Arrays.asList(7, 8);
        check(Integer.valueOf(7).equals(type.getMethod("first", List.class).invoke(null, list)), "the first element");
        check(ArrayCasts.needed() == !System.getProperty("java.specification.version").startsWith("1."),
                "only a JDK after 8 needs it");
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
