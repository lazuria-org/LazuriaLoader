package lazuli.loader.core.hooks;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import lazuli.loader.core.Hooks;
import lazuli.loader.spi.LoaderException;
import org.objectweb.asm.Type;

/** Reflective calls of private game members named in intermediary, for the generated accessors. */
public final class Reflect {
    private static final Map<String, Method> METHODS = new HashMap<>();
    private static final Map<String, java.lang.reflect.Field> FIELDS = new HashMap<>();

    private Reflect() {
    }

    public static Object invokeStatic(String owner, String name, String descriptor, Object... args) {
        return invoke(owner, name, descriptor, null, args);
    }

    /** An instance method, declared by {@code owner} or inherited, on {@code receiver}. */
    public static Object invokeVirtual(String owner, String name, String descriptor, Object receiver, Object... args) {
        return invoke(owner, name, descriptor, receiver, args);
    }

    /** A field of {@code owner} ({@code receiver} {@code null} for a static field). */
    public static Object getField(String owner, String name, String descriptor, Object receiver) {
        try {
            return field(owner, name, descriptor).get(receiver);
        } catch (IllegalAccessException error) {
            throw new LoaderException("access.denied", owner + "#" + name, error);
        }
    }

    public static void setField(String owner, String name, String descriptor, Object receiver, Object value) {
        try {
            field(owner, name, descriptor).set(receiver, value);
        } catch (IllegalAccessException error) {
            throw new LoaderException("access.denied", owner + "#" + name, error);
        }
    }

    private static synchronized java.lang.reflect.Field field(String owner, String name, String descriptor) {
        String key = owner + "#" + name + ":" + descriptor;
        java.lang.reflect.Field field = FIELDS.get(key);
        if (field != null) {
            return field;
        }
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
        FIELDS.put(key, field);
        return field;
    }

    private static Object invoke(String owner, String name, String descriptor, Object receiver, Object... args) {
        Method method = method(owner, name, descriptor);
        try {
            return method.invoke(receiver, args);
        } catch (InvocationTargetException error) {
            Throwable cause = error.getCause();
            if (cause instanceof RuntimeException) {
                throw (RuntimeException) cause;
            }
            throw new LoaderException("access.failed", owner + "#" + name + descriptor, cause);
        } catch (IllegalAccessException error) {
            throw new LoaderException("access.denied", owner + "#" + name + descriptor, error);
        }
    }

    private static synchronized Method method(String owner, String name, String descriptor) {
        String key = owner + "#" + name + descriptor;
        Method method = METHODS.get(key);
        if (method != null) {
            return method;
        }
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
            throw new LoaderException("access.missing", key, error);
        }
        METHODS.put(key, method);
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
