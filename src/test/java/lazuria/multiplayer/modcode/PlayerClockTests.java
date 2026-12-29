package lazuria.multiplayer.modcode;

import java.lang.reflect.Method;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

public final class PlayerClockTests extends ClassLoader implements Opcodes {
    private PlayerClockTests() {
        super(PlayerClockTests.class.getClassLoader());
    }

    private static final String JOB = "(Ljava/lang/Object;)V";

    public static void testEachPlayerGetsEverySixteenthTurn() throws Exception {
        byte[] bytes = PlayerClocks.rewrite(example(false), JOB);
        Class<?> type = new PlayerClockTests().defineClass(null, bytes, 0, bytes.length);
        Method job = type.getMethod("tick", Object.class);
        Object first = new Object();
        Object second = new Object();
        for (int turn = 1; turn <= 65; turn++) {
            for (Object player : new Object[] {first, second}) {
                job.invoke(null, player);
                if (type.getField("due").getBoolean(null) != (turn % 16 == 0)) {
                    throw new AssertionError("wrong turn " + turn);
                }
            }
        }
        if (PlayerClocks.rewrite(example(true), JOB) != null
                || PlayerClocks.rewrite(example(false), "(LWorld;)V") != null) {
            throw new AssertionError("a shared clock or a world job changed");
        }
    }

    public static void testARespawnStartsBothClocksAgain() {
        Object body = new String("network id");
        Object next = new String("network id");
        Object item = new Object();
        PlayerClocks.next(body, "job");
        ItemClocks.put(item, 9, body, "uses");
        if (PlayerClocks.next(next, "job") != 1 || ItemClocks.get(item, next, "uses") != 0) {
            throw new AssertionError("the new body inherited the old one's clocks");
        }
        if (PlayerClocks.next(body, "job") != 2 || ItemClocks.get(item, body, "uses") != 9) {
            throw new AssertionError("a change of world with the same body lost its clocks");
        }
    }

    private static byte[] example(boolean shared) {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        w.visit(V1_8, ACC_PUBLIC, "Job", null, "java/lang/Object", null);
        w.visitField(9, "count", "I", null, null).visitEnd();
        w.visitField(9, "due", "Z", null, null).visitEnd();
        MethodVisitor m = w.visitMethod(9, "tick", JOB, null, null);
        m.visitCode();
        m.visitFieldInsn(GETSTATIC, "Job", "count", "I");
        m.visitInsn(ICONST_1);
        m.visitInsn(IADD);
        m.visitFieldInsn(PUTSTATIC, "Job", "count", "I");
        m.visitInsn(ICONST_0);
        m.visitFieldInsn(PUTSTATIC, "Job", "due", "Z");
        Label end = new Label();
        m.visitFieldInsn(GETSTATIC, "Job", "count", "I");
        m.visitIntInsn(BIPUSH, 16);
        m.visitInsn(IREM);
        m.visitJumpInsn(IFNE, end);
        m.visitInsn(ICONST_1);
        m.visitFieldInsn(PUTSTATIC, "Job", "due", "Z");
        m.visitLabel(end);
        m.visitInsn(RETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();
        if (shared) {
            m = w.visitMethod(9, "world", "()I", null, null);
            m.visitCode();
            m.visitFieldInsn(GETSTATIC, "Job", "count", "I");
            m.visitInsn(IRETURN);
            m.visitMaxs(0, 0);
            m.visitEnd();
        }
        w.visitEnd();
        return w.toByteArray();
    }
}
