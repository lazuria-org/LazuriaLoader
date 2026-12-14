package lazuli.loader.adapter.bridge125.api.era;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A method Forge 1.2.5 adds to a game class for mods to override ({@code isBlockSolidOnSide},
 * {@code onItemUseFirst}). Beta's class has none, so a mod's override keeps Forge's name, and the
 * bridge finds it on the receiver's class by name and parameter types, once per class.
 */
public final class Overrides {
    private static final Method NONE;

    static {
        try {
            NONE = Object.class.getMethod("hashCode");
        } catch (NoSuchMethodException error) {
            throw new ExceptionInInitializerError(error);
        }
    }

    private final String name;
    private final Class<?>[] parameters;
    private final Map<Class<?>, Method> found = new ConcurrentHashMap<>();

    public Overrides(String name, Class<?>... parameters) {
        this.name = name;
        this.parameters = parameters;
    }

    /** The receiver class's public method of that name and parameters, or {@code null}. */
    public Method of(Object receiver) {
        Method method = found.computeIfAbsent(receiver.getClass(), type -> {
            try {
                return type.getMethod(name, parameters);
            } catch (NoSuchMethodException none) {
                return NONE;
            }
        });
        return method == NONE ? null : method;
    }

    /** Calls the override; its own exception passes through as the mod's. */
    public static Object call(Method method, Object receiver, Object... args) {
        try {
            return method.invoke(receiver, args);
        } catch (InvocationTargetException error) {
            Throwable cause = error.getCause();
            if (cause instanceof RuntimeException) {
                throw (RuntimeException) cause;
            } else if (cause instanceof Error) {
                throw (Error) cause;
            }
            throw new IllegalStateException(cause);
        } catch (IllegalAccessException error) {
            throw new IllegalStateException("1.2.5 bridge: " + method, error);
        }
    }
}
