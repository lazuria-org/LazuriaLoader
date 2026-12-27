package lazuli.loader.core.mapping;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;
import lazuli.loader.core.Hooks;
import lazuli.loader.spi.Mappings;
import org.objectweb.asm.Type;

/**
 * The reflective calls {@link ReflectRedirect} sends here: code written against the official
 * names (a jar-mod, the player's own ModLoader) names game classes and members by their official
 * names, and reads them back (class names, stack frames) expecting official names. A name that
 * maps to another runtime name is looked up under that name first; anything else, or a lookup the
 * mapped name does not satisfy, behaves exactly as the plain JDK call. A game class reports its
 * official name.
 */
public final class ReflectNames {
    private static final String FROM = "official";
    /** Whether the JDK hides {@code Field.modifiers} (12 and later) or lacks {@code Thread.target} (19 and later). */
    static final boolean STAND_INS = ThreadTargets.NEEDED || hidden();

    private ReflectNames() {
    }

    private static boolean hidden() {
        try {
            Field.class.getDeclaredField("modifiers");
            return false;
        } catch (NoSuchFieldException gone) {
            return true;
        }
    }

    public static Class<?> forName(String name) throws ClassNotFoundException {
        return Class.forName(className(name), true, loader());
    }

    public static Class<?> forName(String name, boolean initialize, ClassLoader loader)
            throws ClassNotFoundException {
        return Class.forName(className(name), initialize, loader);
    }

    public static Class<?> loadClass(ClassLoader loader, String name) throws ClassNotFoundException {
        return loader.loadClass(className(name));
    }

    public static Field getDeclaredField(Class<?> owner, String name) throws NoSuchFieldException {
        String mapped = fieldName(owner, name);
        if (mapped != null) {
            try {
                return owner.getDeclaredField(mapped);
            } catch (NoSuchFieldException absent) {
                // fall through to the name as written
            }
        }
        try {
            return owner.getDeclaredField(name);
        } catch (NoSuchFieldException absent) {
            if (owner == Field.class && name.equals("modifiers")) {
                return FinalFields.STAND_IN;
            }
            if (owner == Thread.class && name.equals("target")) {
                return ThreadTargets.STAND_IN;
            }
            throw absent;
        }
    }

    /** {@code Field.getInt}: through the {@code modifiers} stand-in, a field's flags ({@link FinalFields}). */
    public static int getInt(Field field, Object target) throws IllegalAccessException {
        return FinalFields.getInt(field, target);
    }

    public static void setInt(Field field, Object target, int value) throws IllegalAccessException {
        FinalFields.setInt(field, target, value);
    }

    /**
     * {@code Class.getDeclaredFields}, where the JDK hides {@code Field.modifiers} or lacks {@code Thread.target}:
     * the list of {@code Field} or {@code Thread} with the stand-in a lookup by name gets, for code that
     * searches the list by name (BetaTweaks, OverrideAPI). Any other class's list is the JDK's.
     */
    public static Field[] getDeclaredFields(Class<?> owner) {
        Field[] fields = owner.getDeclaredFields();
        Field standIn = owner == Field.class ? FinalFields.STAND_IN
                : owner == Thread.class && ThreadTargets.NEEDED ? ThreadTargets.STAND_IN : null;
        if (standIn == null) {
            return fields;
        }
        for (Field field : fields) {
            if (field.getName().equals(standIn.getName())) {
                return fields;
            }
        }
        Field[] out = Arrays.copyOf(fields, fields.length + 1);
        out[fields.length] = standIn;
        return out;
    }

    /** {@code Field.get} on Java 19 and later: through the {@code Thread.target} stand-in, a thread's task. */
    public static Object get(Field field, Object target) throws IllegalAccessException {
        return ThreadTargets.get(field, target);
    }

    public static void set(Field field, Object target, Object value) throws IllegalAccessException {
        FinalFields.set(field, target, value);
    }

    public static Field getField(Class<?> owner, String name) throws NoSuchFieldException {
        String mapped = fieldName(owner, name);
        if (mapped != null) {
            try {
                return owner.getField(mapped);
            } catch (NoSuchFieldException absent) {
                // fall through to the name as written
            }
        }
        return owner.getField(name);
    }

    public static Method getDeclaredMethod(Class<?> owner, String name, Class<?>... parameters)
            throws NoSuchMethodException {
        Method found = game(owner) ? matching(owner.getDeclaredMethods(), name, parameters) : null;
        return found != null ? found : owner.getDeclaredMethod(name, parameters);
    }

    public static Method getMethod(Class<?> owner, String name, Class<?>... parameters) throws NoSuchMethodException {
        Method found = game(owner) ? matching(owner.getMethods(), name, parameters) : null;
        return found != null ? found : owner.getMethod(name, parameters);
    }

    public static String getName(Class<?> type) {
        return officialName(type.getName());
    }

    public static String getSimpleName(Class<?> type) {
        String simple = type.getSimpleName();
        if (simple.isEmpty() || type.isArray() || !game(type)) {
            return simple;
        }
        String official = officialName(type.getName());
        return official.substring(Math.max(official.lastIndexOf('.'), official.lastIndexOf('$')) + 1);
    }

    /**
     * {@code Class.getPackage}: none for a class of the unnamed package, as Java 8 answers. Java 9 and later
     * answer a package named "", and ModLoader then prefixes its mods' class names with a dot.
     */
    public static Package getPackage(Class<?> type) {
        Package found = type.getPackage();
        return found == null || found.getName().isEmpty() ? null : found;
    }

    /** Interned, as the JVM interns member names: code may compare them with {@code ==}. */
    public static String getName(Field field) {
        String official = member(field.getDeclaringClass(), field.getName(), null, false);
        return official != null ? official.intern() : field.getName();
    }

    /** Interned, as the JVM interns member names: code may compare them with {@code ==}. */
    public static String getName(Method method) {
        String official = member(method.getDeclaringClass(), method.getName(), Type.getMethodDescriptor(method), true);
        return official != null ? official.intern() : method.getName();
    }

    private static String member(Class<?> owner, String name, String descriptor, boolean method) {
        if (!game(owner) || !(Hooks.mappings() instanceof RuntimeMappings)) {
            return null;
        }
        return ((RuntimeMappings) Hooks.mappings()).memberName(FROM, internal(owner), name, descriptor, method);
    }

    public static String getClassName(StackTraceElement frame) {
        return officialName(frame.getClassName());
    }

    private static final java.util.concurrent.atomic.AtomicInteger ANONYMOUS = new java.util.concurrent.atomic.AtomicInteger();

    /**
     * {@code Unsafe.defineAnonymousClass} for a class built at run time in official names: the
     * bytes are remapped to runtime names first. The receiver is typed {@code Object} so this class
     * names no internal JDK type.
     */
    public static Class<?> defineAnonymousClass(Object unsafe, Class<?> host, byte[] bytes, Object[] patches)
            throws ReflectiveOperationException {
        byte[] runtime = bytes;
        if (Hooks.booted() && Hooks.mappings() instanceof RuntimeMappings) {
            runtime = ((RuntimeMappings) Hooks.mappings()).remapClass(FROM, bytes);
        }
        try {
            Method define;
            try {
                define = unsafe.getClass().getMethod("defineAnonymousClass", Class.class, byte[].class, Object[].class);
            } catch (NoSuchMethodException removed) {
                return hidden(host, runtime, patches);
            }
            return (Class<?>) define.invoke(unsafe, host, runtime, patches);
        } catch (java.lang.reflect.InvocationTargetException error) {
            Throwable cause = error.getCause();
            if (cause instanceof RuntimeException) {
                throw (RuntimeException) cause;
            }
            if (cause instanceof Error) {
                throw (Error) cause;
            }
            throw error;
        }
    }

    /**
     * Java 17 removed {@code Unsafe.defineAnonymousClass}; its successor is a hidden class defined
     * through a lookup in the host, a nestmate so it reaches the host's private members as an anonymous
     * class did. A hidden class must share the host's package: a class built in another one (InfSprites'
     * proxies of game classes, which carry the name of a class already loaded) moves into the host's package
     * under a numbered name. Constant pool patches have no successor: a call that gives one fails.
     */
    private static Class<?> hidden(Class<?> host, byte[] given, Object[] patches) throws ReflectiveOperationException {
        byte[] bytes = given;
        for (int i = 0; patches != null && i < patches.length; i++) {
            if (patches[i] != null) {
                throw new UnsupportedOperationException("defineAnonymousClass with constant pool patches on Java 17");
            }
        }
        String name = new org.objectweb.asm.ClassReader(bytes).getClassName();
        String hostName = host.getName().replace('.', '/');
        if (!packageOf(name).equals(packageOf(hostName))) {
            // into the host's package, under a name of its own: it may carry a loaded class's name
            String unique = packageOf(hostName) + name.substring(name.lastIndexOf('/') + 1) + "$lazuli$"
                    + ANONYMOUS.incrementAndGet();
            org.objectweb.asm.ClassWriter writer = new org.objectweb.asm.ClassWriter(0);
            new org.objectweb.asm.ClassReader(bytes).accept(new org.objectweb.asm.commons.ClassRemapper(writer,
                    new org.objectweb.asm.commons.SimpleRemapper(org.objectweb.asm.Opcodes.ASM9, name, unique)), 0);
            bytes = writer.toByteArray();
        }
        Class<?> lookupType = java.lang.invoke.MethodHandles.Lookup.class;
        Object lookup = java.lang.invoke.MethodHandles.class.getMethod("privateLookupIn", Class.class, lookupType)
                .invoke(null, host, java.lang.invoke.MethodHandles.lookup());
        Class<?> option = Class.forName("java.lang.invoke.MethodHandles$Lookup$ClassOption");
        Object options = java.lang.reflect.Array.newInstance(option, 1);
        for (Object constant : option.getEnumConstants()) {
            if (constant.toString().equals("NESTMATE")) {
                java.lang.reflect.Array.set(options, 0, constant);
            }
        }
        Object defined = lookupType.getMethod("defineHiddenClass", byte[].class, boolean.class, options.getClass())
                .invoke(lookup, bytes, true, options);
        return (Class<?>) lookupType.getMethod("lookupClass").invoke(defined);
    }

    /** The package part of an internal class name, with its trailing slash; empty for the unnamed package. */
    private static String packageOf(String internal) {
        return internal.substring(0, internal.lastIndexOf('/') + 1);
    }

    /** The official binary name of a runtime class name, or the name unchanged. */
    static String officialName(String name) {
        if (!Hooks.booted() || name == null || name.startsWith("[")) {
            return name;
        }
        String internal = name.replace('.', '/');
        String official = Hooks.mappings().unmapClass(FROM, internal);
        return official.equals(internal) ? name : official.replace('/', '.');
    }

    /** The runtime binary name of a class named in official names, or the name unchanged. */
    static String className(String name) {
        if (!Hooks.booted() || name == null || name.startsWith("[")) {
            return name;
        }
        String internal = name.replace('.', '/');
        String mapped = Hooks.mappings().mapClass(FROM, internal);
        return mapped.equals(internal) ? name : mapped.replace('/', '.');
    }

    private static String fieldName(Class<?> owner, String name) {
        if (!game(owner)) {
            return null;
        }
        Mappings mappings = Hooks.mappings();
        String official = mappings.unmapClass(FROM, internal(owner));
        String mapped = mappings.mapField(FROM, official, name, null);
        return mapped.equals(name) ? null : mapped;
    }

    /** The method whose official name is {@code name}, among methods with exactly these parameters. */
    private static Method matching(Method[] methods, String name, Class<?>[] parameters) {
        Mappings mappings = Hooks.mappings();
        for (Method method : methods) {
            if (!Arrays.equals(method.getParameterTypes(), parameters)) {
                continue;
            }
            String owner = mappings.unmapClass(FROM, internal(method.getDeclaringClass()));
            String descriptor = DescriptorMapper.map(Type.getMethodDescriptor(method),
                    n -> mappings.unmapClass(FROM, n));
            if (!method.getName().equals(name)
                    && mappings.mapMethod(FROM, owner, name, descriptor).equals(method.getName())) {
                return method;
            }
        }
        return null;
    }

    /** A game class: one the official namespace names differently, or one under net/minecraft. */
    private static boolean game(Class<?> owner) {
        if (!Hooks.booted() || owner.isArray() || owner.isPrimitive()) {
            return false;
        }
        String runtime = internal(owner);
        return !Hooks.mappings().unmapClass(FROM, runtime).equals(runtime) || runtime.startsWith("net/minecraft/");
    }

    private static String internal(Class<?> type) {
        return type.getName().replace('.', '/');
    }

    private static ClassLoader loader() {
        return Hooks.booted() ? Hooks.gameLoader() : ReflectNames.class.getClassLoader();
    }
}
