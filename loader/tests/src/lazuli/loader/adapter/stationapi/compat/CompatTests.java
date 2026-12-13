package lazuli.loader.adapter.stationapi.compat;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * The loader's StationAPI and jar-mod patches on small classes built here: a recompiled method takes
 * the original's local slots, and keeps its own when the renaming would change what a load reads; a
 * folded int local is unfolded with the same results; Forge's tessellator gets the game's buffer size
 * field and sized constructor; Forge's mining calls get the game's call and the per-block choice.
 */
public final class CompatTests {
    private CompatTests() {
    }

    public static void testRecompiledLocalsTakeTheOriginalSlots() throws Exception {
        MethodNode original = method(Opcodes.ACC_STATIC, "(I)I", 7, new VarInsnNode(Opcodes.ILOAD, 0),
                new InsnNode(Opcodes.ICONST_2), new InsnNode(Opcodes.IMUL), new VarInsnNode(Opcodes.ISTORE, 5),
                new VarInsnNode(Opcodes.ILOAD, 5), new InsnNode(Opcodes.IRETURN));
        MethodNode copy = method(Opcodes.ACC_STATIC, "(I)I", 3, new InsnNode(Opcodes.ICONST_3),
                new VarInsnNode(Opcodes.ISTORE, 2), new VarInsnNode(Opcodes.ILOAD, 0), new InsnNode(Opcodes.ICONST_2),
                new InsnNode(Opcodes.IMUL), new VarInsnNode(Opcodes.ISTORE, 1), new VarInsnNode(Opcodes.ILOAD, 1),
                new VarInsnNode(Opcodes.ILOAD, 2), new InsnNode(Opcodes.IADD), new InsnNode(Opcodes.IRETURN));
        check(LocalLayout.align("T", original, copy), "the copy was not renumbered");
        check(slots(copy).equals(Arrays.asList(7, 0, 5, 5, 7)), "slots " + slots(copy));
        check((Integer) run(copy, 10) == 23, "the renumbered method computes " + run(copy, 10));
    }

    public static void testRenamingThatChangesAReadIsUndone() throws Exception {
        MethodNode original = method(Opcodes.ACC_STATIC, "()I", 3, new InsnNode(Opcodes.ICONST_1),
                new VarInsnNode(Opcodes.ISTORE, 2), new VarInsnNode(Opcodes.ILOAD, 2), new InsnNode(Opcodes.POP),
                new InsnNode(Opcodes.ICONST_2), new VarInsnNode(Opcodes.ISTORE, 2), new VarInsnNode(Opcodes.ILOAD, 2),
                new InsnNode(Opcodes.IRETURN));
        MethodNode copy = method(Opcodes.ACC_STATIC, "()I", 2, new InsnNode(Opcodes.ICONST_1),
                new VarInsnNode(Opcodes.ISTORE, 0), new InsnNode(Opcodes.ICONST_2), new VarInsnNode(Opcodes.ISTORE, 1),
                new VarInsnNode(Opcodes.ILOAD, 0), new InsnNode(Opcodes.POP), new VarInsnNode(Opcodes.ILOAD, 1),
                new InsnNode(Opcodes.IRETURN));
        check(!LocalLayout.align("T", original, copy), "two live locals were put in one slot");
        check(slots(copy).equals(Arrays.asList(0, 1, 0, 1)), "slots " + slots(copy));
    }

    public static void testFoldedIntLocalIsUnfoldedExactly() throws Exception {
        MethodNode folded = method(Opcodes.ACC_STATIC, "(I)D", 3, new VarInsnNode(Opcodes.ILOAD, 0),
                new IntInsnNode(Opcodes.SIPUSH, 240), new InsnNode(Opcodes.IAND), new InsnNode(Opcodes.I2D),
                new VarInsnNode(Opcodes.DSTORE, 1), new VarInsnNode(Opcodes.DLOAD, 1), new LdcInsnNode(16.0),
                new InsnNode(Opcodes.DADD), new InsnNode(Opcodes.DRETURN));
        MethodNode unfolded = method(Opcodes.ACC_STATIC, "(I)D", 3);
        folded.accept(unfolded);
        unfolded.name = "g";
        check(IntLocals.apply("T", unfolded), "nothing was unfolded");
        List<Integer> ops = new ArrayList<>();
        for (AbstractInsnNode insn : unfolded.instructions) {
            ops.add(insn.getOpcode());
        }
        check(ops.contains(Opcodes.ISTORE) && ops.contains(Opcodes.BIPUSH) && ops.contains(Opcodes.IADD),
                "opcodes " + ops);
        for (int id = -300; id < 70000; id += 7) {
            check(run(folded, id).equals(run(unfolded, id)), "differs at " + id);
        }
    }

    public static void testForgeTessellatorGetsTheGameMembers() throws Exception {
        ClassNode node = new ClassNode();
        node.visit(Opcodes.V1_5, Opcodes.ACC_PUBLIC, ForgeTessellator.CLASS, null, "java/lang/Object", null);
        node.fields.add(new FieldNode(Opcodes.ACC_PRIVATE, "f_96386002", "[I", null, null));
        node.fields.add(new FieldNode(Opcodes.ACC_PRIVATE, "rawBufferSize", "I", null, null));
        MethodNode init = method(Opcodes.ACC_PUBLIC, "()V", 1, new VarInsnNode(Opcodes.ALOAD, 0),
                new MethodInsnNode(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false),
                new VarInsnNode(Opcodes.ALOAD, 0), new InsnNode(Opcodes.ACONST_NULL),
                new FieldInsnNode(Opcodes.PUTFIELD, ForgeTessellator.CLASS, "f_96386002", "[I"),
                new VarInsnNode(Opcodes.ALOAD, 0), new InsnNode(Opcodes.ICONST_0),
                new FieldInsnNode(Opcodes.PUTFIELD, ForgeTessellator.CLASS, "rawBufferSize", "I"),
                new InsnNode(Opcodes.RETURN));
        init.name = "<init>";
        node.methods.add(init);
        check(ForgeTessellator.applies(node), "Forge's tessellator not recognised");
        ForgeTessellator.patch(node);
        Class<?> type = define(node);
        Constructor<?> sized = type.getConstructor(int.class);
        check(buffer(sized.newInstance(48)).length == 48, "the sized constructor's buffer");
        Object plain = type.getConstructor().newInstance();
        check(buffer(plain).length == 65536 && size(plain) == 65536, "Forge's dropped buffer was not allocated again");
    }

    public static void testForgeMiningKeepsBothCalls() throws Exception {
        ClassNode node = new ClassNode();
        node.visit(Opcodes.V1_5, Opcodes.ACC_PUBLIC, ForgeMining.CLASSES.get(0), null, "java/lang/Object", null);
        String block = "net/minecraft/unmapped/C_81592558";
        MethodNode mine = method(0, "(L" + block + ";Lnet/minecraft/unmapped/C_64041439;Lnet/minecraft/unmapped/"
                + "C_40996800;)F", 4, new VarInsnNode(Opcodes.ALOAD, 1), new VarInsnNode(Opcodes.ALOAD, 2),
                new VarInsnNode(Opcodes.ALOAD, 3), new InsnNode(Opcodes.ICONST_0), new InsnNode(Opcodes.ICONST_1),
                new InsnNode(Opcodes.ICONST_2), new MethodInsnNode(Opcodes.INVOKEVIRTUAL, block, "blockStrength",
                "(Lnet/minecraft/unmapped/C_64041439;Lnet/minecraft/unmapped/C_40996800;III)F", false),
                new InsnNode(Opcodes.FRETURN));
        node.methods.add(mine);
        check(ForgeMining.patch(node) == 1, "the Forge call was not rewritten");
        List<String> calls = new ArrayList<>();
        for (AbstractInsnNode insn : mine.instructions) {
            if (insn instanceof MethodInsnNode) {
                calls.add(((MethodInsnNode) insn).name);
            }
        }
        check(calls.equals(Arrays.asList("m_04780401", "decides", "blockStrength")), "calls " + calls);
        StationBlocks.classic(new HashSet<>(Arrays.asList(StringBuilder.class.getName())));
        check(!StationBlocks.decides(new StringBuilder()), "a classic mod's block does not decide");
        check(StationBlocks.decides(new ArrayList<Object>()) && !StationBlocks.decides(null), "a mod's block decides");
    }

    private static MethodNode method(int access, String desc, int maxLocals, AbstractInsnNode... insns) {
        MethodNode method = new MethodNode(Opcodes.ASM9, access | Opcodes.ACC_PUBLIC, "f", desc, null, null);
        for (AbstractInsnNode insn : insns) {
            method.instructions.add(insn);
        }
        method.maxLocals = maxLocals;
        method.maxStack = 8;
        return method;
    }

    private static List<Integer> slots(MethodNode method) {
        List<Integer> out = new ArrayList<>();
        for (AbstractInsnNode insn : method.instructions) {
            if (insn instanceof VarInsnNode) {
                out.add(((VarInsnNode) insn).var);
            }
        }
        return out;
    }

    private static Object run(MethodNode method, int argument) throws Exception {
        ClassNode node = new ClassNode();
        node.visit(Opcodes.V1_5, Opcodes.ACC_PUBLIC, "lazuli/test/Run" + method.name, null, "java/lang/Object", null);
        node.methods.add(method);
        Class<?> type = define(node);
        Method run = type.getMethod(method.name, method.desc.startsWith("(I") ? new Class<?>[] {int.class}
                : new Class<?>[0]);
        node.methods.remove(method);
        return method.desc.startsWith("(I") ? run.invoke(null, argument) : run.invoke(null);
    }

    private static Class<?> define(ClassNode node) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        byte[] bytes = writer.toByteArray();
        return new ClassLoader(CompatTests.class.getClassLoader()) {
            Class<?> define() {
                return defineClass(node.name.replace('/', '.'), bytes, 0, bytes.length);
            }
        }.define();
    }

    private static int[] buffer(Object tessellator) throws Exception {
        Field field = tessellator.getClass().getDeclaredField("f_96386002");
        field.setAccessible(true);
        return (int[]) field.get(tessellator);
    }

    private static int size(Object tessellator) throws Exception {
        Field field = tessellator.getClass().getDeclaredField("f_30381173");
        field.setAccessible(true);
        return field.getInt(tessellator);
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
