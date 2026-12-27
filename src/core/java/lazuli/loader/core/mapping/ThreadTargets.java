package lazuli.loader.core.mapping;

import java.lang.reflect.Field;

/**
 * {@code Thread.target} where the JDK no longer has it. Classic mods find the game through the
 * game thread's {@code Runnable} (ModLoader's and OverrideAPI's {@code getMinecraftInstance} read the
 * private field {@code Thread.target} of the thread named "Minecraft main thread"); from Java 19 on, a
 * thread keeps its task in a holder object, and the field is gone. A lookup of it that fails gets a
 * stand-in; a read of the stand-in from a thread gives that thread's task. Java 18 and earlier still
 * have the field: nothing here is reached, and {@code Field.get} is not redirected ({@link #NEEDED}).
 */
final class ThreadTargets {
    /** Whether the JDK lacks {@code Thread.target}: only then are reads of a field redirected here. */
    static final boolean NEEDED = absent();
    @SuppressWarnings("unused") // the stand-in's own storage; a read goes to the thread's task
    private static Runnable target;
    static final Field STAND_IN;

    static {
        try {
            STAND_IN = ThreadTargets.class.getDeclaredField("target");
        } catch (NoSuchFieldException impossible) {
            throw new ExceptionInInitializerError(impossible);
        }
    }

    private ThreadTargets() {
    }

    private static boolean absent() {
        try {
            Thread.class.getDeclaredField("target");
            return false;
        } catch (NoSuchFieldException gone) {
            return true;
        }
    }

    /**
     * {@code Field.get}: through the stand-in, the thread's task; any other field as the JDK reads it,
     * made accessible when the read is refused, since the read now comes from the loader's class and not
     * from the mod's.
     */
    static Object get(Field field, Object owner) throws IllegalAccessException {
        if (field.equals(STAND_IN)) {
            return owner instanceof Thread ? task((Thread) owner) : null;
        }
        try {
            return field.get(owner);
        } catch (IllegalAccessException refused) {
            field.setAccessible(true);
            return field.get(owner);
        }
    }

    /** The thread's task, from the holder Java 19 and later keep it in; null when it cannot be read. */
    static Runnable task(Thread thread) {
        try {
            Field holder = Thread.class.getDeclaredField("holder");
            holder.setAccessible(true);
            Object held = holder.get(thread);
            Field task = held.getClass().getDeclaredField("task");
            task.setAccessible(true);
            return (Runnable) task.get(held);
        } catch (ReflectiveOperationException | RuntimeException unreadable) {
            return null;
        }
    }
}
