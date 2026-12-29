package lazuria.mods.patches.buildcraft;

import java.lang.reflect.Method;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;

public final class TankTests implements Opcodes {
    private TankTests() {
    }

    public enum Orientations {
        UNKNOWN
    }

    public static final class Tank {
        public int room;
        public int stored;

        public int fill(Orientations side, int amount, int kind, boolean commit) {
            int given = Math.min(room, amount);
            if (commit) {
                stored += given;
            }
            return given;
        }
    }

    public static int getLiquidForFilledItem() {
        return 9;
    }

    public static void testOnlyAWholeCanMayBeSpent() throws Exception {
        String tank = Type.getInternalName(Tank.class);
        String side = Type.getInternalName(Orientations.class);
        ClassNode block = new ClassNode();
        block.visit(V1_8, ACC_PUBLIC, "PourTest", null, "java/lang/Object", null);
        MethodVisitor click = block.visitMethod(ACC_PUBLIC | ACC_STATIC, "click", "(L" + tank + ";)I", null, null);
        click.visitCode();
        click.visitVarInsn(ALOAD, 0);
        click.visitInsn(ACONST_NULL);
        click.visitIntInsn(SIPUSH, 1000);
        click.visitMethodInsn(INVOKESTATIC, Type.getInternalName(TankTests.class), "getLiquidForFilledItem", "()I", false);
        click.visitInsn(ICONST_1);
        click.visitMethodInsn(INVOKEVIRTUAL, tank, "fill", "(L" + side + ";IIZ)I", false);
        click.visitInsn(IRETURN);
        click.visitMaxs(5, 1);
        click.visitEnd();
        if (!TankPatch.pour(block, null)) {
            throw new AssertionError("missing pour");
        }
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        block.accept(w);
        byte[] bytes = w.toByteArray();
        Method pour = new ClassLoader(TankTests.class.getClassLoader()) {
            Class<?> block() {
                return defineClass("PourTest", bytes, 0, bytes.length);
            }
        }.block().getMethod("click", Tank.class);
        Tank dest = new Tank();
        dest.room = 999;
        if ((Integer) pour.invoke(null, dest) != 0 || dest.stored != 0) {
            throw new AssertionError("partial pour");
        }
        dest.room = 1000;
        if ((Integer) pour.invoke(null, dest) != 1000 || dest.stored != 1000) {
            throw new AssertionError("one full pour");
        }
    }
}
