package lazuria.multiplayer.modcode;

import java.io.InputStream;
import java.lang.reflect.Method;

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
