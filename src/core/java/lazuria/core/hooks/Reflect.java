package lazuria.core.hooks;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import lazuria.core.Hooks;
import lazuria.api.LoaderException;
import org.objectweb.asm.Type;

/** Reflective calls of private game members named in intermediary, for the generated accessors. */
public final class Reflect {
    /**
     * A private member by its intermediary names, looked up at its first use: an accessor is asked for each block of a
     * packet, and a lookup by name at each call cost more than the read.
     */
    public static final class Member {
        private final String owner;
        private final String name;
        private final String descriptor;
        private volatile Method method;
        private volatile java.lang.reflect.Field field;

        public Member(String owner, String name, String descriptor) {
            this.owner = owner;
            this.name = name;
            this.descriptor = descriptor;
        }

        private Method method() {
            Method known = method;
            return known != null ? known : (method = Reflect.method(owner, name, descriptor));
        }

        private java.lang.reflect.Field field() {
            java.lang.reflect.Field known = field;
            return known != null ? known : (field = Reflect.field(owner, name, descriptor));
        }
    }

    private Reflect() {
    }

    public static Object invokeStatic(Member member, Object... args) {
        return invoke(member, null, args);
    }

    /** An instance method, declared by its owner or inherited, on {@code receiver}. */
    public static Object invokeVirtual(Member member, Object receiver, Object... args) {
        return invoke(member, receiver, args);
    }

    /** A field ({@code receiver} {@code null} for a static one). */
    public static Object getField(Member member, Object receiver) {
        try {
            return member.field().get(receiver);
        } catch (IllegalAccessException error) {
            throw new LoaderException("access.denied", member.owner + "#" + member.name, error);
        }
    }

    public static void setField(Member member, Object receiver, Object value) {
        try {
            member.field().set(receiver, value);
        } catch (IllegalAccessException error) {
            throw new LoaderException("access.denied", member.owner + "#" + member.name, error);
        }
    }

    private static java.lang.reflect.Field field(String owner, String name, String descriptor) {
        String key = owner + "#" + name + ":" + descriptor;
        java.lang.reflect.Field field = null;
        String runtimeName = Hooks.mappings().mapField("intermediary", owner, name, descriptor);
        try {
            for (Class<?> type = Class.forName(Hooks.mappings().mapClass("intermediary", owner).replace('/', '.'),
                    false, Hooks.gameLoader()); type != null && field == null; type = type.getSuperclass()) {
                for (java.lang.reflect.Field declared : type.getDeclaredFields()) {
                    field = declared.getName().equals(runtimeName) ? declared : field;
                }
            }
        } catch (ClassNotFoundException error) {
            throw new LoaderException("access.missing", key, error);
        }
        if (field == null) {
            throw new LoaderException("access.missing", key);
        }
        field.setAccessible(true);
        return field;
    }

    private static Object invoke(Member member, Object receiver, Object... args) {
        Method method = member.method();
        try {
            return method.invoke(receiver, args);
        } catch (InvocationTargetException error) {
            Throwable cause = error.getCause();
            if (cause instanceof RuntimeException) {
                throw (RuntimeException) cause;
            }
            throw new LoaderException("access.failed", member.owner + "#" + member.name + member.descriptor, cause);
        } catch (IllegalAccessException error) {
            throw new LoaderException("access.denied", member.owner + "#" + member.name + member.descriptor, error);
        }
    }

    private static Method method(String owner, String name, String descriptor) {
        Method method;
        String runtimeOwner = Hooks.mappings().mapClass("intermediary", owner);
        String runtimeName = Hooks.mappings().mapMethod("intermediary", owner, name, descriptor);
        try {
            ClassLoader loader = Hooks.gameLoader();
            Type[] params = Type.getArgumentTypes(Hooks.mappings().mapDescriptor("intermediary", descriptor));
            Class<?>[] types = new Class<?>[params.length];
            for (int i = 0; i < params.length; i++) {
                types[i] = classOf(params[i], loader);
            }
            method = declared(Class.forName(runtimeOwner.replace('/', '.'), false, loader), runtimeName, types);
            method.setAccessible(true);
        } catch (ReflectiveOperationException error) {
            throw new LoaderException("access.missing", owner + "#" + name + descriptor, error);
        }
        return method;
    }

    /** The method a class declares or inherits from a superclass, private ones included. */
    private static Method declared(Class<?> type, String name, Class<?>[] types) throws NoSuchMethodException {
        for (Class<?> c = type; c != null; c = c.getSuperclass()) {
            try {
                return c.getDeclaredMethod(name, types);
            } catch (NoSuchMethodException next) {
                continue;
            }
        }
        throw new NoSuchMethodException(type.getName() + "#" + name);
    }

    private static Class<?> classOf(Type type, ClassLoader loader) throws ClassNotFoundException {
        switch (type.getSort()) {
            case Type.BOOLEAN: return boolean.class;
            case Type.BYTE: return byte.class;
            case Type.CHAR: return char.class;
            case Type.SHORT: return short.class;
            case Type.INT: return int.class;
            case Type.LONG: return long.class;
            case Type.FLOAT: return float.class;
            case Type.DOUBLE: return double.class;
            case Type.ARRAY: return Class.forName(type.getDescriptor().replace('/', '.'), false, loader);
            default: return Class.forName(type.getClassName(), false, loader);
        }
    }
}
