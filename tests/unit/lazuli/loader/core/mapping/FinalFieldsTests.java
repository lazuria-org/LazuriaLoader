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

    /** ModLoader names its mods' classes after its own package: none for the unnamed package, on every JDK. */
    public static void testAClassOfTheUnnamedPackageHasNoPackage() throws Exception {
        org.objectweb.asm.ClassWriter writer = new org.objectweb.asm.ClassWriter(0);
        writer.visit(org.objectweb.asm.Opcodes.V1_8, org.objectweb.asm.Opcodes.ACC_PUBLIC, "mod_Unnamed", null,
                "java/lang/Object", null);
        byte[] bytes = writer.toByteArray();
        Class<?> unnamed = new ClassLoader(FinalFieldsTests.class.getClassLoader()) {
            Class<?> define() {
                return defineClass("mod_Unnamed", bytes, 0, bytes.length);
            }
        }.define();
        check(ReflectNames.getPackage(unnamed) == null, "no package for the unnamed package");
        check(ReflectNames.getPackage(Holder.class).getName().equals("lazuli.loader.core.mapping"), "a named package");
        check("(Ljava/lang/Class;)Ljava/lang/Package;".equals(ReflectRedirect.redirect(
                org.objectweb.asm.Opcodes.INVOKEVIRTUAL, "java/lang/Class", "getPackage", "()Ljava/lang/Package;")),
                "Class.getPackage is redirected");
    }

    /** On a JDK without {@code Unsafe.defineAnonymousClass} (17 and later) the class is defined hidden. */
    public static void testAnAnonymousClassIsDefinedWithoutTheRemovedUnsafeMethod() throws Exception {
        org.objectweb.asm.ClassWriter writer = new org.objectweb.asm.ClassWriter(0);
        writer.visit(org.objectweb.asm.Opcodes.V1_8, org.objectweb.asm.Opcodes.ACC_PUBLIC,
                "lazuli/loader/core/mapping/Anonymous", null, "java/lang/Object", null);
        writer.visitEnd();
        Field theUnsafe = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe");
        theUnsafe.setAccessible(true);
        Class<?> made = ReflectNames.defineAnonymousClass(theUnsafe.get(null), FinalFieldsTests.class,
                writer.toByteArray(), null);
        check(made.getName().startsWith("lazuli.loader.core.mapping.Anonymous"), "defined " + made.getName());
        writer = new org.objectweb.asm.ClassWriter(0);
        writer.visit(org.objectweb.asm.Opcodes.V1_8, org.objectweb.asm.Opcodes.ACC_PUBLIC,
                "lazuli/loader/tests/FinalFieldsTests", null, "java/lang/Object", null);
        writer.visitEnd();
        made = ReflectNames.defineAnonymousClass(theUnsafe.get(null), FinalFieldsTests.class, writer.toByteArray(),
                null);
        check(made.getName().startsWith("lazuli.loader.core.mapping.FinalFieldsTests$lazuli$")
                && made.getClassLoader() == FinalFieldsTests.class.getClassLoader(), "moved " + made.getName());
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
