package lazuli.loader.core.mapping;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;

/**
 * ModLoader's way of writing a static final field, run through the redirected calls: look up
 * {@code Field.modifiers}, clear {@code final} through it, then set the field. On a JDK that hides
 * {@code Field.modifiers} (12 and later) the stand-in carries it out; on Java 8 the JDK's own field does.
 */
public final class FinalFieldsTests {
    private FinalFieldsTests() {
    }

    static final class Holder {
        static final String[] ARMOUR = {"cloth", "chain"};
        final String[] own = {"a"};
    }

    public static void testModLoaderClearsFinalThenSets() throws Exception {
        Field modifiers = ReflectNames.getDeclaredField(Field.class, "modifiers");
        modifiers.setAccessible(true);
        Field armour = Holder.class.getDeclaredFields()[0];
        check(armour.getName().equals("ARMOUR"), "first declared field");
        armour.setAccessible(true);
        int flags = ReflectNames.getInt(modifiers, armour);
        check((flags & Modifier.FINAL) != 0, "final before");
        ReflectNames.setInt(modifiers, armour, flags & ~Modifier.FINAL);
        check((ReflectNames.getInt(modifiers, armour) & Modifier.FINAL) == 0, "final cleared");
        String[] replaced = {"cloth", "chain", "ruby"};
        ReflectNames.set(armour, null, replaced);
        check(Holder.ARMOUR.length == 3 || armour.get(null) == replaced, "static final field written");
        Holder holder = new Holder();
        Field own = Holder.class.getDeclaredField("own");
        own.setAccessible(true);
        ReflectNames.set(own, holder, new String[] {"b"});
        check(holder.own[0].equals("b"), "instance field written as before");
    }

    public static void testOtherFieldsPassThrough() throws Exception {
        Field own = Holder.class.getDeclaredField("own");
        check(ReflectNames.getDeclaredField(Holder.class, "own").equals(own), "plain lookup");
        try {
            ReflectNames.getDeclaredField(Holder.class, "modifiers");
            throw new AssertionError("only Field.modifiers has a stand-in");
        } catch (NoSuchFieldException expected) {
            check(expected.getMessage().contains("modifiers"), "the JDK's own message");
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
