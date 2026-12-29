package lazuria.mods.patches.swarm;

import java.lang.reflect.Proxy;
import lazuria.api.Mappings;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;

public final class SwarmTests extends ClassLoader {
    private SwarmTests() {
        super(SwarmTests.class.getClassLoader());
    }

    public static class Tag {
        public int life;
        public boolean b(String key) { return life > 0 && key.equals("Life"); }
    }

    public static class Parent {
        public int reads;
        public int writes;
        public void a(Tag tag) { reads++; }
        public void b(Tag tag) { writes++; }
    }

    public static class Insect extends Parent {
        public int life = 80;
        public void a(Tag tag) { super.a(tag); tag.life = life; }
        public void b(Tag tag) { super.b(tag); life = tag.life; }
    }

    public static void testSavingASwarmDoesNotKillIt() throws Exception {
        ClassNode n = new ClassNode();
        try (java.io.InputStream in = Insect.class.getResourceAsStream("SwarmTests$Insect.class")) {
            new ClassReader(in).accept(n, 0);
        }
        Mappings names = (Mappings) Proxy.newProxyInstance(SwarmTests.class.getClassLoader(),
                new Class<?>[] {Mappings.class}, (p, m, a) -> a.length == 4 ? a[2] :
                        a[1].toString().replace("nu", Type.getInternalName(Tag.class)));
        if (!SwarmPatch.repair(n, names)) {
            throw new AssertionError("no save pair");
        }
        ClassWriter out = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        n.accept(out);
        byte[] bytes = out.toByteArray();
        Class<?> type = new SwarmTests().defineClass(null, bytes, 0, bytes.length);
        Parent bee = (Parent) type.newInstance();
        java.lang.reflect.Field life = type.getField("life");
        Tag old = new Tag();
        bee.a(old);
        if (life.getInt(bee) != 80 || old.life != 0) {
            throw new AssertionError("old tags leave the constructor's life alone");
        }
        Tag tag = new Tag();
        life.setInt(bee, 34);
        bee.b(tag);
        if (life.getInt(bee) != 34 || tag.life != 34 || bee.writes != 1 || bee.reads != 1) {
            throw new AssertionError("wrong direction");
        }
        Parent next = (Parent) type.newInstance();
        next.a(tag);
        if (life.getInt(next) != 34 || next.reads != 1 || next.writes != 0) {
            throw new AssertionError("both parent and bee read once");
        }
    }
}
