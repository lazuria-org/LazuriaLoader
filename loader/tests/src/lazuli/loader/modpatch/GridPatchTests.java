package lazuli.loader.modpatch;

import java.util.HashMap;
import java.util.Map;
import lazuli.loader.modpatch.mangotweaks.MangoTweaksGridPatch;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/** Mango Tweaks' crafting grid read, in its shape: the patched read builds a stack only for a saved slot. */
public final class GridPatchTests {
    private static final String TAG = "gridtest/Tag";
    private static final String STACK = "gridtest/Stack";
    private static final String BASE = "meefy/mangotweak/PlayerBaseMangoTweak";

    private GridPatchTests() {
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    /** The four slots are read in a loop; with only {@code stack1} saved the patched read makes one stack. */
    public static void testMangoTweaksReadsOnlyTheSavedGridSlots() throws Exception {
        Map<String, byte[]> classes = new HashMap<>();
        classes.put(TAG, tag());
        classes.put(STACK, stack());
        byte[] base = base();
        check(MangoTweaksGridPatch.patch(base) != null, "the grid read is found");
        check(made(classes, base) == 4, "the mod reads each of its four slots");
        classes.put(BASE, MangoTweaksGridPatch.patch(base));
        check(made(classes, null) == 1, "the patched mod reads the saved slot only");
    }

    private static int made(Map<String, byte[]> classes, byte[] base) throws Exception {
        Map<String, byte[]> all = new HashMap<>(classes);
        if (base != null) {
            all.put(BASE, base);
        }
        ClassLoader loader = new ClassLoader(GridPatchTests.class.getClassLoader()) {
            @Override
            protected Class<?> findClass(String name) throws ClassNotFoundException {
                byte[] bytes = all.get(name.replace('.', '/'));
                if (bytes == null) {
                    throw new ClassNotFoundException(name);
                }
                return defineClass(name, bytes, 0, bytes.length);
            }
        };
        Class<?> tagType = loader.loadClass(TAG.replace('/', '.'));
        Object tag = tagType.getConstructor().newInstance();
        @SuppressWarnings("unchecked")
        Map<String, Object> tags = (Map<String, Object>) tagType.getField("tags").get(tag);
        tags.put("stack1", tag);
        Class<?> baseType = loader.loadClass(BASE.replace('/', '.'));
        baseType.getField("saved").set(null, tag);
        Object player = baseType.getConstructor().newInstance();
        java.lang.reflect.Method read = baseType.getDeclaredMethod("readCustomData");
        read.setAccessible(true);
        read.invoke(player);
        return loader.loadClass(STACK.replace('/', '.')).getField("made").getInt(null);
    }

    /** {@code class Tag { public Map tags = new HashMap(); public Tag k(String key) { return new Tag(); } }} */
    private static byte[] tag() {
        ClassWriter w = writer();
        w.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC, TAG, null, "java/lang/Object", null);
        w.visitField(Opcodes.ACC_PUBLIC, "tags", "Ljava/util/Map;", null, null);
        MethodVisitor m = w.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitTypeInsn(Opcodes.NEW, "java/util/HashMap");
        m.visitInsn(Opcodes.DUP);
        m.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/util/HashMap", "<init>", "()V", false);
        m.visitFieldInsn(Opcodes.PUTFIELD, TAG, "tags", "Ljava/util/Map;");
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(0, 0);
        m = w.visitMethod(Opcodes.ACC_PUBLIC, "k", "(Ljava/lang/String;)L" + TAG + ";", null, null);
        m.visitTypeInsn(Opcodes.NEW, TAG);
        m.visitInsn(Opcodes.DUP);
        m.visitMethodInsn(Opcodes.INVOKESPECIAL, TAG, "<init>", "()V", false);
        m.visitInsn(Opcodes.ARETURN);
        m.visitMaxs(0, 0);
        return w.toByteArray();
    }

    /** {@code class Stack { public static int made; public int c; Stack(Tag t) { made++; } }} */
    private static byte[] stack() {
        ClassWriter w = writer();
        w.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC, STACK, null, "java/lang/Object", null);
        w.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "made", "I", null, null);
        w.visitField(Opcodes.ACC_PUBLIC, "c", "I", null, null);
        MethodVisitor m = w.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "(L" + TAG + ";)V", null, null);
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        m.visitFieldInsn(Opcodes.GETSTATIC, STACK, "made", "I");
        m.visitInsn(Opcodes.ICONST_1);
        m.visitInsn(Opcodes.IADD);
        m.visitFieldInsn(Opcodes.PUTSTATIC, STACK, "made", "I");
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(0, 0);
        return w.toByteArray();
    }

    /** {@code for (i = 0; i < 4; i++) { Stack s = new Stack(saved.k("stack" + i)); if (s.c == 0) continue; } } */
    private static byte[] base() {
        ClassWriter w = writer();
        w.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC, BASE, null, "java/lang/Object", null);
        w.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "saved", "L" + TAG + ";", null, null);
        MethodVisitor m = w.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(0, 0);
        m = w.visitMethod(Opcodes.ACC_PRIVATE, "readCustomData", "()V", null, null);
        Label loop = new Label();
        Label next = new Label();
        Label done = new Label();
        m.visitFieldInsn(Opcodes.GETSTATIC, BASE, "saved", "L" + TAG + ";");
        m.visitVarInsn(Opcodes.ASTORE, 1);
        m.visitInsn(Opcodes.ICONST_0);
        m.visitVarInsn(Opcodes.ISTORE, 2);
        m.visitLabel(loop);
        m.visitVarInsn(Opcodes.ILOAD, 2);
        m.visitInsn(Opcodes.ICONST_4);
        m.visitJumpInsn(Opcodes.IF_ICMPGE, done);
        // a jump to the slot's end without the stack, never taken: javac's frame there has the stack's scope ended
        m.visitVarInsn(Opcodes.ILOAD, 2);
        m.visitJumpInsn(Opcodes.IFLT, next);
        m.visitTypeInsn(Opcodes.NEW, STACK);
        m.visitInsn(Opcodes.DUP);
        m.visitVarInsn(Opcodes.ALOAD, 1);
        m.visitTypeInsn(Opcodes.NEW, "java/lang/StringBuilder");
        m.visitInsn(Opcodes.DUP);
        m.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/StringBuilder", "<init>", "()V", false);
        m.visitLdcInsn("stack");
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/StringBuilder", "append",
                "(Ljava/lang/String;)Ljava/lang/StringBuilder;", false);
        m.visitVarInsn(Opcodes.ILOAD, 2);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/StringBuilder", "append", "(I)Ljava/lang/StringBuilder;",
                false);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/StringBuilder", "toString", "()Ljava/lang/String;", false);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, TAG, "k", "(Ljava/lang/String;)L" + TAG + ";", false);
        m.visitMethodInsn(Opcodes.INVOKESPECIAL, STACK, "<init>", "(L" + TAG + ";)V", false);
        m.visitVarInsn(Opcodes.ASTORE, 3);
        m.visitVarInsn(Opcodes.ALOAD, 3);
        m.visitFieldInsn(Opcodes.GETFIELD, STACK, "c", "I");
        m.visitJumpInsn(Opcodes.IFEQ, next);
        m.visitLabel(next);
        m.visitIincInsn(2, 1);
        m.visitJumpInsn(Opcodes.GOTO, loop);
        m.visitLabel(done);
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(0, 0);
        return w.toByteArray();
    }

    private static ClassWriter writer() {
        return new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS) {
            @Override
            protected String getCommonSuperClass(String a, String b) {
                return "java/lang/Object";
            }
        };
    }
}
