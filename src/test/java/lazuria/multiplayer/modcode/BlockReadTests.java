package lazuria.multiplayer.modcode;

import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

public final class BlockReadTests extends ClassLoader implements Opcodes {
    private BlockReadTests() {
        super(BlockReadTests.class.getClassLoader());
    }

    public Object player;

    public static void testBlockReadsKeepThePlaceUnlessTheModReusesIt() throws Exception {
        BlockReadTests world = new BlockReadTests();
        world.player = new Object();
        Class<?> type = world.build();
        Object block = type.getConstructor().newInstance();
        Object near = new Object();
        ModLocalPlayer.BlockRead previous = ModLocalPlayer.block;
        try {
            ModLocalPlayer.block = (player, reader, at, x, y, z) ->
                    reader == block && at == world && x == -7 && y == 8 && z == 11 ? near : player;
            for (String name : new String[] {"tick", "changed", "reused"}) {
                Object answer = type.getMethod(name, BlockReadTests.class, int.class, int.class, int.class)
                        .invoke(block, world, -7, 8, 11);
                if (answer != (name.equals("tick") ? near : world.player)) {
                    throw new AssertionError(name);
                }
            }
        } finally {
            ModLocalPlayer.block = previous;
        }
    }

    private Class<?> build() {
        String world = getClass().getName().replace('.', '/');
        String desc = "L" + world + ";";
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        w.visit(V1_8, ACC_PUBLIC, "Machine", null, "java/lang/Object", null);
        MethodVisitor init = w.visitMethod(1, "<init>", "()V", null, null);
        init.visitCode();
        init.visitVarInsn(ALOAD, 0);
        init.visitMethodInsn(INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        init.visitInsn(RETURN);
        init.visitMaxs(0, 0);
        init.visitEnd();
        for (String name : new String[] {"tick", "changed", "reused"}) {
            MethodVisitor m = w.visitMethod(1, name, "(" + desc + "III)Ljava/lang/Object;", null, null);
            m.visitCode();
            if (name.equals("changed")) {
                m.visitIincInsn(3, 1);
            } else if (name.equals("reused")) {
                m.visitInsn(ICONST_0);
                m.visitVarInsn(ISTORE, 0);
            }
            m.visitVarInsn(ALOAD, 1);
            m.visitFieldInsn(GETFIELD, world, "player", "Ljava/lang/Object;");
            m.visitInsn(ARETURN);
            m.visitMaxs(0, 0);
            m.visitEnd();
        }
        w.visitEnd();
        byte[] bytes = ModLocalPlayer.rewrite(w.toByteArray(), world, "player", "Ljava/lang/Object;", desc);
        return defineClass(null, bytes, 0, bytes.length);
    }
}
