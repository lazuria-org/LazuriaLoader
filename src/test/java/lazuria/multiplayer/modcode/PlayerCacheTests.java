package lazuria.multiplayer.modcode;

import java.lang.reflect.Method;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

public final class PlayerCacheTests extends ClassLoader implements Opcodes {
    private PlayerCacheTests() {
        super(PlayerCacheTests.class.getClassLoader());
    }

    public Object player;

    public static byte[] cachedFactory(org.objectweb.asm.ClassReader reader, String player) {
        ClassWriter writer = new ClassWriter(0);
        reader.accept(writer, 0);
        return PlayerCache.rewrite(writer.toByteArray(), "Game", "local", "LLocal;", player);
    }

    public static void testAOnceCachedPlayerFollowsTheGuestAndAFakeDoesNot() throws Exception {
        PlayerCacheTests game = new PlayerCacheTests();
        game.player = new Object();
        Class<?> holder = game.build("Notes", true);
        Class<?> tool = game.build("Tool", false);
        holder.getMethod("remember", PlayerCacheTests.class).invoke(null, game);
        Method read = tool.getMethod("use");
        Object first = new Object();
        Object second = new Object();
        Object before = PlayerCache.enter(first);
        try {
            expect(read, first);
            Object outer = PlayerCache.enter(second);
            expect(read, second);
            PlayerCache.enter(outer);
            expect(read, first);
        } finally {
            PlayerCache.enter(before);
        }
        expect(read, game.player);
        Object machine = new Object();
        holder.getMethod("machine", Object.class).invoke(null, machine);
        before = PlayerCache.enter(first);
        try {
            expect(read, machine);
        } finally {
            PlayerCache.enter(before);
        }
    }

    private static void expect(Method read, Object player) throws Exception {
        if (read.invoke(null) != player) {
            throw new AssertionError("the wrong player");
        }
    }

    private Class<?> build(String name, boolean holder) {
        String game = getClass().getName().replace('.', '/');
        String type = "Ljava/lang/Object;";
        ClassWriter w = new ClassWriter(0);
        w.visit(V1_8, ACC_PUBLIC, name, null, "java/lang/Object", null);
        if (holder) {
            w.visitField(9, "saved", type, null, null).visitEnd();
            for (boolean direct : new boolean[] {true, false}) {
                MethodVisitor m = w.visitMethod(9, direct ? "remember" : "machine",
                        "(" + (direct ? "L" + game + ";" : type) + ")V", null, null);
                m.visitCode();
                m.visitVarInsn(ALOAD, 0);
                if (direct) {
                    m.visitFieldInsn(GETFIELD, game, "player", type);
                }
                m.visitFieldInsn(PUTSTATIC, "Notes", "saved", type);
                m.visitInsn(RETURN);
                m.visitMaxs(1, 1);
                m.visitEnd();
            }
        } else {
            MethodVisitor m = w.visitMethod(9, "use", "()" + type, null, null);
            m.visitCode();
            m.visitFieldInsn(GETSTATIC, "Notes", "saved", type);
            m.visitInsn(ARETURN);
            m.visitMaxs(1, 0);
            m.visitEnd();
        }
        w.visitEnd();
        byte[] bytes = PlayerCache.rewrite(w.toByteArray(), game, "player", type, "LPlayer;");
        return defineClass(null, bytes, 0, bytes.length);
    }
}
