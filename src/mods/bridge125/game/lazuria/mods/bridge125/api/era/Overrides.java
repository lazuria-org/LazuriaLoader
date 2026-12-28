package lazuria.mods.bridge125.api.era;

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

    /**
     * The receiver class's public method of that name and parameters, or {@code null}. The class itself need not be
     * public (RedPower's view of the world a moving frame carries): the game calls such a method as any other.
     */
    public Method of(Object receiver) {
        Method known = found.get(receiver.getClass()); // each step of the world's light asks: no lock for what is known
        return known == null ? search(receiver) : known == NONE ? null : known;
    }

    private Method search(Object receiver) {
        Method method = found.computeIfAbsent(receiver.getClass(), type -> {
            try {
                Method m = type.getMethod(name, parameters);
                m.setAccessible(true);
                return m;
            } catch (NoSuchMethodException none) {
                return NONE;
            }
        });
        return method == NONE ? null : method;
    }

    /**
     * The method of that name and parameters the receiver's class or a parent declares, protected ones
     * included (Forge's {@code getDrag}), or {@code null}. Use one instance for this or {@link #of}, not both.
     */
    public Method declared(Object receiver) {
        Method method = found.computeIfAbsent(receiver.getClass(), type -> {
            for (Class<?> c = type; c != null; c = c.getSuperclass()) {
                try {
                    Method m = c.getDeclaredMethod(name, parameters);
                    m.setAccessible(true);
                    return m;
                } catch (NoSuchMethodException none) {
                    // a parent may declare it
                }
            }
            return NONE;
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
