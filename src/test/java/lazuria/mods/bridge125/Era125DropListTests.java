package lazuria.mods.bridge125;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.List;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

public final class Era125DropListTests {
    private Era125DropListTests() {
    }

    public static void testABreakerCanIterateNoDrops() throws Exception {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC, "NoStock", null, "uu", null);
        MethodVisitor method = w.visitMethod(Opcodes.ACC_PUBLIC, "getBlockDropped",
                "(Lfd;IIIII)Ljava/util/ArrayList;", null, null);
        method.visitCode();
        method.visitInsn(Opcodes.ACONST_NULL);
        method.visitInsn(Opcodes.ARETURN);
        method.visitMaxs(0, 0);
        method.visitEnd();
        w.visitEnd();
        ClassLoader game = Bridge125Tests.client(Collections.singletonMap("NoStock.class", w.toByteArray()));
        Field field = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe");
        field.setAccessible(true);
        Object block = field.getType().getMethod("allocateInstance", Class.class)
                .invoke(field.get(null), game.loadClass("NoStock"));
        Method drops = game.loadClass("lazuria.mods.bridge125.api.era.Drops").getMethod("dropped",
                game.loadClass("uu"), game.loadClass("fd"), int.class, int.class, int.class, int.class, int.class);
        Object[] args = {block, null, 0, 0, 0, 0, 0};
        List<?> first = (List<?>) drops.invoke(null, args);
        if (first.iterator().hasNext() || drops.invoke(null, args) == first) {
            throw new AssertionError("each caller needs its own empty list");
        }
    }
}
