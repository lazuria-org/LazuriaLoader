package lazuria.mods.patches.ee2;

import java.io.InputStream;
import lazuria.multiplayer.modcode.ModLocalPlayer;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;

public final class PedestalTests extends ClassLoader {
    public String player = "visitor";

    public PedestalTests() {
        super(PedestalTests.class.getClassLoader());
    }

    public static PedestalTests game() {
        return new PedestalTests();
    }

    public static final class Stand {
        public Object activationPlayer;
        public Object spared;

        public void doWatch() {
            spared = game().player;
        }
    }

    public static void testWatchExcludesActivatorOrNobody() throws Exception {
        byte[] raw;
        try (InputStream in = Stand.class.getResourceAsStream("PedestalTests$Stand.class")) {
            ClassWriter copy = new ClassWriter(0);
            new ClassReader(in).accept(copy, 0);
            raw = copy.toByteArray();
        }
        byte[] nearby = ModLocalPlayer.rewrite(raw, Type.getInternalName(PedestalTests.class), "player", "Ljava/lang/String;");
        for (byte[] code : new byte[][] {raw, nearby}) {
            ClassNode node = new ClassNode();
            new ClassReader(code).accept(node, 0);
            if (!PedestalPatch.select(node)) {
                throw new AssertionError("watch query missed");
            }
            ClassWriter out = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            node.accept(out);
            byte[] bytes = out.toByteArray();
            Class<?> type = new PedestalTests().defineClass(null, bytes, 0, bytes.length);
            Object stand = type.getConstructor().newInstance();
            for (Object user : new Object[] {new Object(), null}) {
                type.getField("activationPlayer").set(stand, user);
                type.getMethod("doWatch").invoke(stand);
                if (type.getField("spared").get(stand) != user) {
                    throw new AssertionError("wrong exemption");
                }
            }
        }
    }
}
