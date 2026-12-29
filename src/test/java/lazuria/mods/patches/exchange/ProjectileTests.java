package lazuria.mods.patches.exchange;

import java.io.InputStream;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.tree.ClassNode;

public final class ProjectileTests extends ClassLoader {
    public static final ProjectileTests GAME = new ProjectileTests();
    public Object player;

    private ProjectileTests() {
        super(ProjectileTests.class.getClassLoader());
    }

    public static ProjectileTests game() {
        return GAME;
    }

    public static final class Shot {
        public Shot(Object world, Object player) {
        }

        public boolean skip(Object candidate) {
            if (candidate == game().player) {
                return true;
            }
            return false;
        }
    }

    public static void testEssenceSpareDoesNotFollowTheNearestPlayer() throws Exception {
        ClassNode node = new ClassNode();
        try (InputStream in = Shot.class.getResourceAsStream("ProjectileTests$Shot.class")) {
            new ClassReader(in).accept(node, 0);
        }
        if (!ProjectilePatch.spare(node)) {
            throw new AssertionError("missed exclusion");
        }
        ClassWriter out = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(out);
        byte[] bytes = out.toByteArray();
        Class<?> type = new ProjectileTests().defineClass(null, bytes, 0, bytes.length);
        Object user = new Object();
        Object shot = type.getConstructor(Object.class, Object.class).newInstance(new Object(), user);
        GAME.player = new Object();
        java.lang.reflect.Method skip = type.getMethod("skip", Object.class);
        if (!(Boolean) skip.invoke(shot, user) || (Boolean) skip.invoke(shot, GAME.player)) {
            throw new AssertionError("wrong player spared");
        }
    }
}
