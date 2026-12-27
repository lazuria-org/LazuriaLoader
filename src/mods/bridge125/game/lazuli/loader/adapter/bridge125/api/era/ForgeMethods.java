package lazuli.loader.adapter.bridge125.api.era;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A 1.2.5 mod's {@code type.getMethod(name, parameters)} on a game class, for a method Forge 1.2.5 adds
 * there: mods test for Forge so ({@code Block.class.getMethod("isGenMineableReplaceable", ...)}). Beta's
 * class has no such method; when the bridge carries it out (the loader's table, by the game class's runtime
 * name), the answer is the bridge's static helper, which takes the receiver first. Any other lookup is the
 * JDK's.
 */
public final class ForgeMethods {
    /** Runtime class and Forge name to the helper's class and name. */
    private static final Map<String, String[]> HELPERS = new HashMap<>();

    private ForgeMethods() {
    }

    /** {@code mod.init}: lines {@code <runtime class>\t<name>\t<helper class>\t<helper name>}. */
    public static synchronized void table(List<String> lines) {
        for (String line : lines) {
            String[] f = line.split("\t");
            HELPERS.put(f[0] + "." + f[1], new String[] {f[2], f[3]});
        }
    }

    public static Method getMethod(Class<?> type, String name, Class<?>... parameters) throws NoSuchMethodException {
        try {
            return type.getMethod(name, parameters);
        } catch (NoSuchMethodException missing) {
            for (Class<?> at = type; at != null; at = at.getSuperclass()) {
                String[] helper;
                synchronized (ForgeMethods.class) {
                    helper = HELPERS.get(at.getName() + "." + name);
                }
                Method found = helper == null ? null : helper(helper, parameters.length);
                if (found != null) {
                    return found;
                }
            }
            throw missing;
        }
    }

    /** The helper of that name taking the receiver and the parameters, or the parameters alone. */
    private static Method helper(String[] helper, int parameters) {
        try {
            for (Method method : Class.forName(helper[0], false, ForgeMethods.class.getClassLoader()).getMethods()) {
                int count = method.getParameterTypes().length;
                if (method.getName().equals(helper[1]) && Modifier.isStatic(method.getModifiers())
                        && (count == parameters + 1 || count == parameters)) {
                    return method;
                }
            }
        } catch (ClassNotFoundException error) {
            throw new IllegalStateException("1.2.5 bridge: " + helper[0], error);
        }
        return null;
    }
}
