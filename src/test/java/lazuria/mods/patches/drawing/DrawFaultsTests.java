package lazuria.mods.patches.drawing;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import lazuria.api.Diagnostics;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/** A mod's block whose drawing throws is left out of its chunk's picture. */
public final class DrawFaultsTests {
    private DrawFaultsTests() {
    }

    /** Stands for the game's tesselator. */
    public static class Corners {
        public static final Corners ONE = new Corners();
        public int count;
        public int at;
        public boolean on;
        public double shift;
    }

    /** Stands for the game's block, and draws itself. */
    public static class Block {
        public void draw(Drawing by) {
            Corners.ONE.count += 4;
            Corners.ONE.at += 32;
        }
    }

    /** A mod's, which throws half way. */
    public static class Broken extends Block {
        @Override
        public void draw(Drawing by) {
            super.draw(by);
            Corners.ONE.shift = 9.0;
            throw new NullPointerException("no block entity");
        }
    }

    /** A mod's, which has the corners drawn itself before it throws. */
    public static class Flushing extends Block {
        @Override
        public void draw(Drawing by) {
            Corners.ONE.count = 0;
            Corners.ONE.at = 0;
            Corners.ONE.on = false;
            throw new IllegalStateException("drawn already");
        }
    }

    /** Stands for what the game's block renderer keeps. */
    public static class Drawing {
        public int face;
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    /** A block renderer, guarded, in the class file version given: {@code draw(block, x, y, z)} has the block draw itself. */
    private static Object renderer(int version) throws Exception {
        String drawing = Type.getInternalName(Drawing.class);
        String block = Type.getInternalName(Block.class);
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(version, Opcodes.ACC_PUBLIC, "lazuria/mods/patches/drawing/Renderer", null, drawing, null);
        MethodVisitor m = w.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        m.visitCode();
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitMethodInsn(Opcodes.INVOKESPECIAL, drawing, "<init>", "()V", false);
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();
        w.visitField(Opcodes.ACC_PUBLIC, "turned", "I", null, null).visitEnd();
        m = w.visitMethod(Opcodes.ACC_PUBLIC, "draw", "(L" + block + ";III)Z", null, null);
        m.visitCode();
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitInsn(Opcodes.ICONST_3);
        m.visitFieldInsn(Opcodes.PUTFIELD, "lazuria/mods/patches/drawing/Renderer", "turned", "I");
        m.visitVarInsn(Opcodes.ALOAD, 1);
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, block, "draw", "(L" + drawing + ";)V", false);
        m.visitInsn(Opcodes.ICONST_1);
        m.visitInsn(Opcodes.IRETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();
        w.visitEnd();
        String desc = "(L" + block + ";III)Z";
        byte[] guarded = DrawFaultsPatch.guard(w.toByteArray(), "draw", desc);
        check(DrawFaultsPatch.guard(guarded, "other", desc) == null, "a renderer without the method is left alone");
        return new ClassLoader(DrawFaultsTests.class.getClassLoader()) {
            Class<?> type() {
                return defineClass("lazuria.mods.patches.drawing.Renderer", guarded, 0, guarded.length);
            }
        }.type().newInstance();
    }

    private static boolean draws(Object renderer, Block block) throws Exception {
        Method draw = renderer.getClass().getMethod("draw", Block.class, int.class, int.class, int.class);
        return (Boolean) draw.invoke(renderer, block, 1, 2, 3);
    }

    public static void testABlockWhoseDrawingThrowsIsLeftOut() throws Exception {
        List<String> log = new ArrayList<>();
        Diagnostics diagnostics = (Diagnostics) Proxy.newProxyInstance(DrawFaultsTests.class.getClassLoader(),
                new Class<?>[] {Diagnostics.class}, (proxy, method, args) -> {
                    log.add(String.valueOf(args[args.length - 1]));
                    return null;
                });
        FaultLines lines = new FaultLines(diagnostics);
        for (int version : new int[] {Opcodes.V1_5, Opcodes.V1_8}) {
            Object by = renderer(version);
            DrawFaultsPatch.using(Block.class.getName()::equals, new DrawState(Corners.class.getName(), "ONE", "count", "at"),
                    lines);
            Corners.ONE.count = 8;
            Corners.ONE.at = 64;
            Corners.ONE.on = true;
            Corners.ONE.shift = 1.5;
            check(draws(by, new Block()) && Corners.ONE.count == 12, "the game's own is drawn");
            by.getClass().getField("turned").setInt(by, 0);
            check(!draws(by, new Broken()), "nothing is drawn of the broken one");
            check(Corners.ONE.count == 12 && Corners.ONE.at == 96 && Corners.ONE.shift == 1.5
                    && by.getClass().getField("turned").getInt(by) == 0,
                    "all stands as before it");
            check(!draws(by, new Flushing()) && Corners.ONE.count == 0 && Corners.ONE.at == 0
                    && Corners.ONE.on, "what was drawn is not drawn again, and the drawing goes on");
        }
        check(log.size() == 2 && log.get(0).contains("Broken at 1 2 3" + DrawFaultsPatch.MARK) && log.get(0).contains("\n\tat "),
                "each told once, with its stack: " + log);
        try {
            DrawFaultsPatch.using(type -> true, new DrawState(Corners.class.getName(), "ONE", "count", "at"), lines);
            draws(renderer(Opcodes.V1_5), new Block() {
                @Override
                public void draw(Drawing by) {
                    throw new NullPointerException("the game's own");
                }
            });
            check(false, "the game's own still throws");
        } catch (InvocationTargetException thrown) {
            check(thrown.getCause() instanceof NullPointerException, "as it was: " + thrown.getCause());
        }
    }
}
