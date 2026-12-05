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

    private Reflect() {
    }

    public static Object invokeStatic(String owner, String name, String descriptor, Object... args) {
        Method method = method(owner, name, descriptor);
        try {
            return method.invoke(null, args);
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
            method = Class.forName(runtimeOwner.replace('/', '.'), false, loader)
                    .getDeclaredMethod(runtimeName, types);
            method.setAccessible(true);
        } catch (ReflectiveOperationException error) {
            throw new LoaderException("access.missing", key, error);
        }
        METHODS.put(key, method);
        return method;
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
