package lazuria.mods.patches.aether;

import java.lang.reflect.Proxy;
import lazuria.api.Mappings;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

public final class LoreTests extends ClassLoader {
    private static boolean open;

    private LoreTests() {
        super(LoreTests.class.getClassLoader());
    }

    public static boolean isGUIOpen(Class<?> type) {
        return type == null && !open;
    }

    public static final class Books {
        public int count;
        public void KeyboardEvent(Object key) { count++; }
    }

    public static void testTypingInANoteGivesNoBook() throws Exception {
        ClassNode n = new ClassNode();
        try (java.io.InputStream in = Books.class.getResourceAsStream("LoreTests$Books.class")) {
            new ClassReader(in).accept(n, 0);
        }
        Mappings names = (Mappings) Proxy.newProxyInstance(LoreTests.class.getClassLoader(),
                new Class<?>[] {Mappings.class}, (p, m, a) -> "(Ljava/lang/Object;)V");
        if (!LorePatch.onlyInWorld(n, names)) {
            throw new AssertionError("no key");
        }
        for (MethodNode m : n.methods) {
            for (org.objectweb.asm.tree.AbstractInsnNode i : m.instructions) {
                if (i.getOpcode() == Opcodes.INVOKESTATIC && ((MethodInsnNode) i).owner.equals("ModLoader")) {
                    ((MethodInsnNode) i).owner = Type.getInternalName(LoreTests.class);
                }
            }
        }
        ClassWriter out = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        n.accept(out);
        byte[] bytes = out.toByteArray();
        Class<?> type = new LoreTests().defineClass(null, bytes, 0, bytes.length);
        Object books = type.newInstance();
        open = true;
        type.getMethod("KeyboardEvent", Object.class).invoke(books, "b");
        open = false;
        type.getMethod("KeyboardEvent", Object.class).invoke(books, "b");
        if (type.getField("count").getInt(books) != 1) {
            throw new AssertionError("only the press in play should give a book");
        }
    }
}
