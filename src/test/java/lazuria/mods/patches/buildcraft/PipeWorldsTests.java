package lazuria.mods.patches.buildcraft;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import lazuria.api.Mappings;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;

public final class PipeWorldsTests extends ClassLoader {
    private PipeWorldsTests() {
        super(PipeWorldsTests.class.getClassLoader());
    }

    public static final class World {
    }

    public static final class Region {
        private World world;
    }

    public static final class Pipes {
        public static final HashMap<Object, Pipes> worlds = new HashMap<>();

        public static Pipes getWorld(Object view) {
            return null;
        }
    }

    public static void testTwoWorldsAndARegionSeeTheirOwnPipes() throws Exception {
        ClassNode node = new ClassNode();
        try (java.io.InputStream in = Pipes.class.getResourceAsStream("PipeWorldsTests$Pipes.class")) {
            new ClassReader(in).accept(node, 0);
        }
        Mappings names = (Mappings) Proxy.newProxyInstance(PipeWorldsTests.class.getClassLoader(),
                new Class<?>[] {Mappings.class}, (p, method, args) -> Type.getInternalName(World.class));
        if (!PipeWorldsPatch.separate(node, names)) {
            throw new AssertionError("missed world lookup");
        }
        ClassWriter out = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(out);
        byte[] bytes = out.toByteArray();
        Class<?> type = new PipeWorldsTests().defineClass(null, bytes, 0, bytes.length);
        Method index = type.getMethod("getWorld", Object.class);
        World first = new World();
        Region region = new Region();
        region.world = first;
        Object a = index.invoke(null, first);
        Object b = index.invoke(null, new World());
        if (a == b || a != index.invoke(null, region) || a != index.invoke(null, first)) {
            throw new AssertionError("same coordinates in different worlds");
        }
        index.invoke(null, new Object());
        java.util.Map<?, ?> held = (java.util.Map<?, ?>) type.getField("worlds").get(null);
        if (held.size() != 2 || held.remove(first) != a || a == index.invoke(null, region)) {
            throw new AssertionError("the old world's index survived removal");
        }
    }
}
