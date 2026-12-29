package lazuria.mods.patches.buildcraft;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import lazuria.api.Mappings;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;

public final class BuilderWorldTests extends ClassLoader {
    private BuilderWorldTests() {
        super(BuilderWorldTests.class.getClassLoader());
    }

    public static final class Actor {
        public final Object world;
        public Actor(Object world) { this.world = world; }
    }

    public static final class Factory {
        private static Actor buildCraftPlayer;

        public static Actor getBuildCraftPlayer(Object world) {
            if (buildCraftPlayer == null) {
                buildCraftPlayer = new Actor(world);
            }
            return buildCraftPlayer;
        }
    }

    public static void testTheFillerPlayerBelongsToItsWorld() throws Exception {
        check(false);
        check(true);
    }

    private static void check(boolean host) throws Exception {
        ClassNode n = new ClassNode();
        try (java.io.InputStream in = Factory.class.getResourceAsStream("BuilderWorldTests$Factory.class")) {
            ClassReader reader = new ClassReader(in);
            if (host) {
                reader = new ClassReader(lazuria.multiplayer.modcode.PlayerCacheTests.cachedFactory(reader,
                        Type.getDescriptor(Actor.class)));
            }
            reader.accept(n, 0);
        }
        Mappings names = (Mappings) Proxy.newProxyInstance(BuilderWorldTests.class.getClassLoader(),
                new Class<?>[] {Mappings.class}, (p, m, a) -> {
                    if (m.getName().equals("mapField")) {
                        return "world";
                    }
                    return a[1].toString().replace("fd", "java/lang/Object").replace("gs", Type.getInternalName(Actor.class))
                            .replace("sn", Type.getInternalName(Actor.class));
                });
        if (!BuilderWorldPatch.player(n, names)) {
            throw new AssertionError("no factory");
        }
        ClassWriter out = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        n.accept(out);
        byte[] bytes = out.toByteArray();
        Class<?> type = new BuilderWorldTests().defineClass(null, bytes, 0, bytes.length);
        Method get = type.getMethod("getBuildCraftPlayer", Object.class);
        Object a = new Object();
        Object b = new Object();
        Actor first = (Actor) get.invoke(null, a);
        if (get.invoke(null, a) != first || ((Actor) get.invoke(null, b)).world != b || first.world != a
                || ((Actor) get.invoke(null, a)).world != a) {
            throw new AssertionError("a filler used the wrong player's world");
        }
    }
}
