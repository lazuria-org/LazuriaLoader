package lazuria.multiplayer.modcode;

import java.io.InputStream;
import java.lang.reflect.Method;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

public final class ItemClockTests extends ClassLoader {
    private ItemClockTests() {
        super(ItemClockTests.class.getClassLoader());
    }

    public static final class Charm {
        public int uses;
        public boolean healed;

        public void wear(Object stack, Object world, Object player) {
            uses++;
            healed = false;
            if (uses % 10 == 0) {
                healed = true;
            }
            if (uses > 100) {
                uses = 1;
            }
        }
    }

    public static void testAClockCannotUseAnOverwrittenPlayer() throws Exception {
        for (int store : new int[] {Opcodes.ISTORE, Opcodes.LSTORE, Opcodes.DSTORE}) {
            ClassNode node = new ClassNode();
            try (InputStream in = Charm.class.getResourceAsStream("ItemClockTests$Charm.class")) {
                new ClassReader(in).accept(node, 0);
            }
            MethodNode wear = node.methods.stream().filter(m -> m.name.equals("wear")).findFirst().get();
            // A wide store in the preceding slot also takes the player's slot.
            wear.instructions.insert(new VarInsnNode(store, store == Opcodes.ISTORE ? 3 : 2));
            wear.instructions.insert(new InsnNode(store == Opcodes.ISTORE ? Opcodes.ICONST_0
                    : store == Opcodes.LSTORE ? Opcodes.LCONST_0 : Opcodes.DCONST_0));
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
            node.accept(writer);
            byte[] original = writer.toByteArray();
            new ItemClockTests().defineClass(null, original, 0, original.length).getDeclaredMethods();
            byte[] bytes = ItemClocks.rewrite(original, wear.desc);
            if (bytes != null) {
                new ItemClockTests().defineClass(null, bytes, 0, bytes.length).getDeclaredMethods();
                throw new AssertionError("a job with no player left was split");
            }
        }
    }

    public static void testTwoUsersOfOneItemHealOnTheirOwnTurns() throws Exception {
        byte[] bytes;
        try (InputStream in = Charm.class.getResourceAsStream("ItemClockTests$Charm.class")) {
            org.objectweb.asm.ClassWriter w = new org.objectweb.asm.ClassWriter(0);
            new org.objectweb.asm.ClassReader(in).accept(w, 0);
            bytes = ItemClocks.rewrite(w.toByteArray(), "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)V");
        }
        Class<?> type = new ItemClockTests().defineClass(null, bytes, 0, bytes.length);
        Object charm = type.getConstructor().newInstance();
        Method wear = type.getMethod("wear", Object.class, Object.class, Object.class);
        Object[] players = {new Object(), new Object()};
        for (int i = 1; i <= 115; i++) {
            for (Object player : players) {
                wear.invoke(charm, charm, null, player);
                if (type.getField("healed").getBoolean(charm) != (i % 10 == 0)) {
                    throw new AssertionError("wrong healing turn " + i);
                }
            }
        }
    }
}
