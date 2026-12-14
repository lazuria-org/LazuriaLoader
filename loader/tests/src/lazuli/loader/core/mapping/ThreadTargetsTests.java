package lazuli.loader.core.mapping;

import java.lang.reflect.Field;

/**
 * ModLoader's way of finding the game, run through the redirected calls: look up {@code Thread.target},
 * then read it from the game's thread. On a JDK without the field (19 and later) the stand-in reads the
 * thread's task (when {@code java.lang} is open to the loader, as the launch opens it); on older JDKs the
 * JDK's own field does. Other field reads pass through.
 */
public final class ThreadTargetsTests {
    private ThreadTargetsTests() {
    }

    static final class Holder {
        private final String own = "kept";
    }

    public static void testTheGameThreadsTargetIsFoundThroughTheLookup() throws Exception {
        Runnable game = () -> { };
        Thread thread = new Thread(game, "Minecraft main thread");
        Field target = ReflectNames.getDeclaredField(Thread.class, "target");
        check(target.getName().equals("target"), "a field named target");
        Object read;
        try {
            target.setAccessible(true);
            read = ReflectNames.get(target, thread);
        } catch (RuntimeException closed) { // Java 9 to 18 without java.lang opened: the JDK's own refusal
            return;
        }
        // without java.lang opened the holder is unreadable too, and the stand-in reads null
        check(read == game || ThreadTargets.NEEDED && read == ThreadTargets.task(thread), "the thread's task, read "
                + read);
    }

    public static void testAFieldListSearchedByNameFindsTheStandIns() throws Exception {
        check(has(ReflectNames.getDeclaredFields(Thread.class), "target"), "Thread's list has no target");
        check(has(ReflectNames.getDeclaredFields(Field.class), "modifiers"), "Field's list has no modifiers");
        check(ReflectNames.getDeclaredFields(Holder.class).length == Holder.class.getDeclaredFields().length,
                "another class's list changed");
    }

    private static boolean has(Field[] fields, String name) {
        for (Field field : fields) {
            if (field.getName().equals(name)) {
                return true;
            }
        }
        return false;
    }

    public static void testOtherFieldReadsPassThrough() throws Exception {
        Field own = Holder.class.getDeclaredField("own");
        check("kept".equals(ReflectNames.get(own, new Holder())), "a private field read as the JDK reads it");
        Field stand = ThreadTargets.STAND_IN;
        check(ReflectNames.get(stand, "not a thread") == null, "the stand-in reads nothing from another object");
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
