package lazuria.mods.patches.creeps;

import java.lang.reflect.Proxy;
import lazuria.api.Mappings;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;

public final class ThiefTests extends ClassLoader {
    private ThiefTests() {
        super(ThiefTests.class.getClassLoader());
    }

    public static final class Tag {
        public Tag inside;
        public int count;
        public String mark;

        public boolean b(String key) { return inside != null; }
        public Tag k(String key) { return inside; }
        public void a(String key, Tag saved) { inside = saved; }
    }

    public static final class Stack {
        public int a;
        public String mark;

        public Stack(Tag tag) {
            a = tag.count;
            mark = tag.mark;
        }

        public Stack k() { return new Stack(a(new Tag())); }

        public Tag a(Tag tag) {
            tag.count = a;
            tag.mark = mark;
            return tag;
        }
    }

    public static final class Carrier {
        public Stack stolengood;
        public int stolenamount;
        public int tempDamage;
        public boolean stolen;
        public Stack dropped;

        public void take() { stolen = true; }
        public void a(Tag tag) { }
        public void b(Tag tag) { }

        public void drop(Object cause) {
            if (stolengood != null && tempDamage > 0) {
                dropped = stolengood.k();
                stolengood = null;
            }
        }
    }

    public static void testOnlyTheStolenPartReturnsAfterReload() throws Exception {
        ClassNode node = new ClassNode();
        try (java.io.InputStream in = Carrier.class.getResourceAsStream("ThiefTests$Carrier.class")) {
            new ClassReader(in).accept(node, 0);
        }
        Mappings names = (Mappings) Proxy.newProxyInstance(ThiefTests.class.getClassLoader(),
                new Class<?>[] {Mappings.class}, (p, method, args) -> {
                    if (args.length == 4) {
                        return args[2];
                    }
                    return args[1].toString().replace("iz", Type.getInternalName(Stack.class))
                            .replace("nu", Type.getInternalName(Tag.class));
                });
        if (!ThiefPatch.keep(node, names)) {
            throw new AssertionError("missed a transfer");
        }
        ClassWriter out = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(out);
        byte[] bytes = out.toByteArray();
        Class<?> type = new ThiefTests().defineClass(null, bytes, 0, bytes.length);
        Object thief = type.newInstance();
        Tag tag = new Tag();
        type.getMethod("a", Tag.class).invoke(thief, tag);
        if (type.getField("stolen").getBoolean(thief)) {
            throw new AssertionError("invented loot in an old save");
        }
        Stack rest = new Stack(tag);
        rest.a = 9;
        rest.mark = "blue";
        type.getField("stolengood").set(thief, rest);
        type.getField("stolenamount").setInt(thief, 3);
        type.getMethod("take").invoke(thief);
        rest.mark = "red";
        type.getMethod("b", Tag.class).invoke(thief, tag);
        Object next = type.newInstance();
        type.getMethod("a", Tag.class).invoke(next, tag);
        type.getMethod("drop", Object.class).invoke(next, rest);
        Stack dropped = (Stack) type.getField("dropped").get(next);
        if (!type.getField("stolen").getBoolean(next) || rest.a != 9 || dropped.a != 3 || !"blue".equals(dropped.mark)
                || type.getField("stolengood").get(next) != null) {
            throw new AssertionError("the remainder and the stolen part must stay separate");
        }
    }
}
