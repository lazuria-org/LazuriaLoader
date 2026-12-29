package lazuria.mods.patches.drawing;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import lazuria.api.Diagnostics;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/** A mod's entity whose drawing throws is left out for a while, and what it left half done is undone. */
public final class ModelFaultsTests {
    private ModelFaultsTests() {
    }

    /** Stands for OpenGL. */
    public static class Gl {
        static int depth = 3;
        static int asked;
        static boolean writes = true;
        static final Set<Integer> ON = new HashSet<>();

        public static int glGetInteger(int what) {
            asked++;
            return depth;
        }

        public static boolean glGetBoolean(int what) {
            return writes;
        }

        public static boolean glIsEnabled(int what) {
            return ON.contains(what);
        }

        public static void glMatrixMode(int mode) {
        }

        public static void glPopMatrix() {
            depth--;
        }

        public static void glDepthMask(boolean to) {
            writes = to;
        }

        public static void glEnable(int what) {
            ON.add(what);
        }

        public static void glDisable(int what) {
            ON.remove(what);
        }
    }

    /** Stands for the game's entity, which has itself drawn. */
    public static class Thing {
        int drawn;

        public void draw(double x, float turn) {
            drawn++;
        }
    }

    /** A mod's, which throws with its matrices pushed and the light off. */
    public static class Beam extends Thing {
        boolean whole;

        @Override
        public void draw(double x, float turn) {
            super.draw(x, turn);
            if (!whole) {
                Gl.depth += 2;
                Gl.writes = false;
                Gl.ON.remove(0x0B50);
                Gl.ON.add(0x0BE2);
                throw new NullPointerException("no picture");
            }
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    /** A dispatcher, guarded, in the class file version given: {@code draw(thing, x, turn)} has the thing draw itself. */
    private static Object dispatcher(int version) throws Exception {
        String thing = Type.getInternalName(Thing.class);
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(version, Opcodes.ACC_PUBLIC, "lazuria/mods/patches/drawing/Dispatcher", null, "java/lang/Object", null);
        MethodVisitor m = w.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        m.visitCode();
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();
        String desc = "(L" + thing + ";DF)V";
        m = w.visitMethod(Opcodes.ACC_PUBLIC, "draw", desc, null, null);
        m.visitCode();
        m.visitVarInsn(Opcodes.ALOAD, 1);
        m.visitVarInsn(Opcodes.DLOAD, 2);
        m.visitVarInsn(Opcodes.FLOAD, 4);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, thing, "draw", "(DF)V", false);
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();
        w.visitEnd();
        byte[] guarded = ModelGuard.guard(w.toByteArray(), "draw", desc, 1);
        check(ModelGuard.guard(guarded, "other", desc, 1) == null, "a dispatcher without the method is left alone");
        return new ClassLoader(ModelFaultsTests.class.getClassLoader()) {
            Class<?> type() {
                return defineClass("lazuria.mods.patches.drawing.Dispatcher", guarded, 0, guarded.length);
            }
        }.type().newInstance();
    }

    private static void draw(Object by, Thing thing) throws Exception {
        by.getClass().getMethod("draw", Thing.class, double.class, float.class).invoke(by, thing, 1.0, 2.0F);
    }

    public static void testAnEntityWhoseDrawingThrowsIsLeftOut() throws Exception {
        List<String> log = new ArrayList<>();
        Diagnostics diagnostics = (Diagnostics) Proxy.newProxyInstance(ModelFaultsTests.class.getClassLoader(),
                new Class<?>[] {Diagnostics.class}, (proxy, method, args) -> {
                    log.add(String.valueOf(args[args.length - 1]));
                    return null;
                });
        FaultLines lines = new FaultLines(diagnostics);
        for (int version : new int[] {Opcodes.V1_5, Opcodes.V1_8}) {
            Object by = dispatcher(version);
            ModelFaultsPatch.using(type -> !type.equals(Beam.class.getName()), new DrawState("none", "", "", ""), Gl.class, lines);
            Gl.ON.clear();
            Gl.ON.add(0x0B50);
            Gl.asked = 0;
            Thing game = new Thing();
            for (int i = 0; i < 100; i++) {
                draw(by, game);
            }
            check(game.drawn == 100 && Gl.asked < 20, "all is drawn, and OpenGL asked seldom: " + Gl.asked);
            Beam beam = new Beam();
            draw(by, beam);
            check(Gl.depth == 3 && Gl.writes && Gl.ON.equals(java.util.Collections.singleton(0x0B50)), "all stands as before it");
            draw(by, beam);
            check(beam.drawn == 1, "left out for a while");
            Beam other = new Beam();
            other.whole = true;
            draw(by, other);
            check(other.drawn == 1, "another of its kind is drawn");
        }
        check(log.size() == 1 && log.get(0).contains("Beam" + ModelFaultsPatch.MARK) && log.get(0).contains("\n\tat "),
                "told once, with its stack: " + log);
        try {
            draw(dispatcher(Opcodes.V1_5), new Thing() {
                @Override
                public void draw(double x, float turn) {
                    throw new NullPointerException("the game's own");
                }
            });
            check(false, "the game's own still throws");
        } catch (InvocationTargetException thrown) {
            check(thrown.getCause() instanceof NullPointerException, "as it was: " + thrown.getCause());
        }
    }
}
