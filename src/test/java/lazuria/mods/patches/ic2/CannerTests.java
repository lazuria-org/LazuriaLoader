package lazuria.mods.patches.ic2;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import lazuria.api.Mappings;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;

public final class CannerTests extends ClassLoader {
    private CannerTests() {
        super(CannerTests.class.getClassLoader());
    }

    public static final class Tag {
        private final Map<String, Short> data = new HashMap<>();
        public short d(String key) { return data.getOrDefault(key, (short) 0); }
        public void a(String key, short value) { data.put(key, value); }
    }

    public static final class Machine {
        public short progress;
        public short energy;
        public void a(Tag tag) { energy = tag.d("energy"); }
        public void b(Tag tag) { tag.a("energy", energy); }
    }

    public static void testTheCannerKeepsPaidTicksAndEnergy() throws Exception {
        ClassNode node = new ClassNode();
        try (java.io.InputStream in = Machine.class.getResourceAsStream("CannerTests$Machine.class")) {
            new ClassReader(in).accept(node, 0);
        }
        Mappings names = (Mappings) Proxy.newProxyInstance(CannerTests.class.getClassLoader(),
                new Class<?>[] {Mappings.class}, (p, m, a) -> a.length == 4 ? a[2] : Type.getInternalName(Tag.class));
        if (!CannerPatch.progress(node, names)) {
            throw new AssertionError("missing canner pair");
        }
        ClassWriter out = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(out);
        byte[] bytes = out.toByteArray();
        Class<?> type = new CannerTests().defineClass(null, bytes, 0, bytes.length);
        Object machine = type.newInstance();
        type.getField("progress").setShort(machine, (short) 599);
        type.getField("energy").setShort(machine, (short) 17);
        Tag saved = new Tag();
        type.getMethod("b", Tag.class).invoke(machine, saved);
        Object next = type.newInstance();
        type.getMethod("a", Tag.class).invoke(next, saved);
        if (type.getField("progress").getShort(next) != 599 || type.getField("energy").getShort(next) != 17) {
            throw new AssertionError("lost paid work or changed the mod's own data");
        }
        type.getMethod("a", Tag.class).invoke(next, new Tag());
        if (type.getField("progress").getShort(next) != 0) {
            throw new AssertionError("old save started part way through a job");
        }
    }
}
