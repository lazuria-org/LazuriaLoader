package lazuria.mods.bridge125.translate;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import lazuria.api.AdapterContext;

/**
 * Calls a static method of a class of the bridge's API, which lives on the game class path, by
 * name: the adapter's side of a hook site. The first method of that name is used, found once.
 */
public final class GameCall {
    private final AdapterContext context;
    private final String type;
    private final Map<String, Method> methods = new HashMap<>();

    public GameCall(AdapterContext context, String type) {
        this.context = context;
        this.type = type;
    }

    /** The method's result; a failure inside it stops the game as the mod's own error would. */
    public Object call(String name, Object... args) {
        try {
            return method(name).invoke(null, args);
        } catch (InvocationTargetException error) {
            Throwable cause = error.getCause();
            if (cause instanceof RuntimeException) {
                throw (RuntimeException) cause;
            }
            throw new IllegalStateException(cause);
        } catch (ReflectiveOperationException error) {
            throw context.diagnostics().fatal("bridge125.call", type + "." + name, error.toString());
        }
    }

    private synchronized Method method(String name) throws ReflectiveOperationException {
        Method method = methods.get(name);
        if (method == null) {
            for (Method declared : Class.forName(type, true, context.classPath().gameLoader()).getMethods()) {
                method = declared.getName().equals(name) ? declared : method;
            }
            if (method == null) {
                throw new NoSuchMethodException(type + "." + name);
            }
            methods.put(name, method);
        }
        return method;
    }
}
