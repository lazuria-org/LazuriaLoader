package lazuria.mods.patches.thaumcraft;

import java.lang.reflect.Method;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/** The options that say how much taint the world gets ({@link ThaumcraftTaint}). */
public final class ThaumcraftTaintTests {
    private static final String AURA = "thaumcraft/SIAuraChunk";

    private ThaumcraftTaintTests() {
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private static void choose(int natural, int pollution, int spread, boolean land) {
        ThaumcraftTaint.natural = natural;
        ThaumcraftTaint.pollution = pollution;
        ThaumcraftTaint.spread = spread;
        ThaumcraftTaint.land = land;
    }

    /** The mod's own way when nothing is chosen, none at 0, and a half is one every other time. */
    public static void testTheAmountsFollowTheOptions() {
        try {
            check(ThaumcraftTaint.polluted(8, 5) == 8 && ThaumcraftTaint.flows(3) == 3 && ThaumcraftTaint.born(1) == 1,
                    "as the mod was made");
            choose(0, 0, 0, false);
            check(ThaumcraftTaint.polluted(8, 5) == 5 && ThaumcraftTaint.flows(3) == 0 && ThaumcraftTaint.born(1) == 0,
                    "none");
            check(ThaumcraftTaint.polluted(2, 5) == 2, "what cleans a chunk still does");
            choose(2, 50, 200, true);
            check(ThaumcraftTaint.flows(3) == 6 && ThaumcraftTaint.born(1) == 2, "twice as much");
            int all = 0;
            for (int i = 0; i < 10000; i++) {
                all += ThaumcraftTaint.polluted(1, 0);
            }
            check(all > 4500 && all < 5500, "a half of ten thousand: " + all);
        } finally {
            choose(-1, 100, 100, true);
        }
    }

    /** The aura's turn in the shape the mod has it: one more from pollution, then an amount from the neighbour. */
    public static void testTheAurasTurnAsksForBoth() throws Exception {
        ClassWriter aura = new ClassWriter(0);
        aura.visit(Opcodes.V1_5, Opcodes.ACC_PUBLIC, AURA, null, "java/lang/Object", null);
        aura.visitField(Opcodes.ACC_PUBLIC, "taint", "S", null, null).visitEnd();
        MethodVisitor made = aura.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        made.visitVarInsn(Opcodes.ALOAD, 0);
        made.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        made.visitInsn(Opcodes.RETURN);
        made.visitMaxs(1, 1);
        ClassWriter events = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        events.visit(Opcodes.V1_5, Opcodes.ACC_PUBLIC, "thaumcraft/ThaumCraftEvents", null, "java/lang/Object", null);
        MethodVisitor m = events.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "updateAura", "(L" + AURA + ";L" + AURA
                + ";)V", null, null);
        add(m, 0, Opcodes.ICONST_1, Opcodes.IADD);
        m.visitLdcInsn(6.0f);
        m.visitInsn(Opcodes.F2I);
        m.visitVarInsn(Opcodes.ISTORE, 2);
        add(m, 0, Opcodes.ILOAD, Opcodes.IADD);
        add(m, 1, Opcodes.ILOAD, Opcodes.ISUB);
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(0, 0);
        int[] found = new int[1];
        byte[] edited = ThaumcraftCode.edit(events.toByteArray(), ThaumcraftTaint::events, found);
        check(found[0] == 2, "two places: " + found[0]);
        ClassLoader both = new ClassLoader(ThaumcraftTaintTests.class.getClassLoader()) {
            @Override
            protected Class<?> findClass(String name) {
                byte[] bytes = name.endsWith("SIAuraChunk") ? aura.toByteArray() : edited;
                return defineClass(name, bytes, 0, bytes.length);
            }
        };
        Class<?> chunk = both.loadClass("thaumcraft.SIAuraChunk");
        Method turn = both.loadClass("thaumcraft.ThaumCraftEvents").getMethod("updateAura", chunk, chunk);
        try {
            check(taints(chunk, turn).equals("107 194"), "as the mod was made: " + taints(chunk, turn));
            choose(-1, 0, 100, true);
            check(taints(chunk, turn).equals("106 194"), "no pollution: " + taints(chunk, turn));
            choose(-1, 100, 0, true);
            check(taints(chunk, turn).equals("101 200"), "nothing flows, and nothing is lost: " + taints(chunk, turn));
            choose(-1, 100, 50, true);
            check(taints(chunk, turn).equals("104 197"), "half flows: " + taints(chunk, turn));
        } finally {
            choose(-1, 100, 100, true);
        }
    }

    private static void add(MethodVisitor m, int chunk, int number, int how) {
        m.visitVarInsn(Opcodes.ALOAD, chunk);
        m.visitInsn(Opcodes.DUP);
        m.visitFieldInsn(Opcodes.GETFIELD, AURA, "taint", "S");
        if (number == Opcodes.ILOAD) {
            m.visitVarInsn(number, 2);
        } else {
            m.visitInsn(number);
        }
        Label line = new Label();
        m.visitLabel(line);
        m.visitInsn(how);
        m.visitInsn(Opcodes.I2S);
        m.visitFieldInsn(Opcodes.PUTFIELD, AURA, "taint", "S");
    }

    private static String taints(Class<?> type, Method turn) throws Exception {
        Object own = type.getConstructor().newInstance();
        Object next = type.getConstructor().newInstance();
        type.getField("taint").setShort(own, (short) 100);
        type.getField("taint").setShort(next, (short) 200);
        turn.invoke(null, own, next);
        return type.getField("taint").getShort(own) + " " + type.getField("taint").getShort(next);
    }
}
