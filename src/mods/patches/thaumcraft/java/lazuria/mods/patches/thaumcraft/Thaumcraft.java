package lazuria.mods.patches.thaumcraft;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import lazuria.core.Hooks;
import lazuria.mods.patches.GuestMessages;

/** The mod's own classes, found by their names once it runs: what the patch's two sides, host and guest, both ask of it. */
final class Thaumcraft {
    static final String CHANNEL = "Lazuria125Thaum";
    /** The kinds of message: an aura, the places the mod lists, what is known; a guest's stamp of the meteor boots, its jump key. */
    static final int AURA = 0;
    static final int PLACES = 1;
    static final int RESEARCH = 2;
    static final int STAMP = 3;
    static final int RISE = 4;
    /** A guest's client has begun with nothing known: it is to be told all again. */
    static final int BEGUN = 5;
    /** The runes the crystal ball has read, which the mod keeps with the world. */
    static final int RUNES = 6;
    /** A player near this guest uses a wand. */
    static final int USES = 7;
    static final String READ = "thaumcraft.SealData";
    static final String READ_AS = "ThaumSeals";
    static final String[] THREE = {"rune1", "rune2", "rune3"};
    /** These two are in no package. */
    static final String MOD = "mod_ThaumCraft";
    static final String CORE = "ThaumCraftCore";
    private static final String BRIDGE = "lazuria.mods.bridge125.api.guests.GuestActs";
    private static final Map<String, Field> FIELDS = new ConcurrentHashMap<>();
    private static final Map<String, Method> METHODS = new ConcurrentHashMap<>();
    private static Object mod;

    private Thaumcraft() {
    }

    /** The mod as the bridge loaded it. */
    static Object mod() {
        if (mod == null) {
            try {
                for (Object loaded : (java.util.List<?>) Class.forName("lazuria.mods.bridge125.api.ModLoader", true,
                        Hooks.gameLoader()).getMethod("getLoadedMods").invoke(null)) {
                    mod = loaded.getClass().getSimpleName().equals(MOD) ? loaded : mod;
                }
            } catch (ReflectiveOperationException error) {
                throw new IllegalStateException(error);
            }
        }
        return mod;
    }

    static Object get(String type, String field, Object of) {
        try {
            return field(type, field).get(of);
        } catch (IllegalAccessException error) {
            throw new IllegalStateException(error);
        }
    }

    static void set(String type, String field, Object of, Object value) {
        try {
            field(type, field).set(of, value);
        } catch (IllegalAccessException error) {
            throw new IllegalStateException(error);
        }
    }

    private static Field field(String type, String name) {
        return FIELDS.computeIfAbsent(type + "." + name, key -> {
            try {
                Field field = GuestMessages.type(type).getDeclaredField(name);
                field.setAccessible(true);
                return field;
            } catch (NoSuchFieldException error) {
                throw new IllegalStateException(error);
            }
        });
    }

    /** Calls the class's only method of that name and number of arguments. */
    static Object call(String type, String name, Object of, Object... arguments) {
        Method method = METHODS.computeIfAbsent(type + "." + name + arguments.length, key ->
                find(GuestMessages.type(type), name, arguments.length));
        return invoke(method, of, arguments);
    }

    /** Calls the method of that name that takes nothing. */
    static Object call(Class<?> type, String name, Object of) {
        return invoke(METHODS.computeIfAbsent(type.getName() + "." + name, key -> find(type, name, 0)), of);
    }

    /** Calls one of the bridge's acts, and answers what it does. */
    static Object bridge(String name, Object... arguments) {
        Method method = METHODS.computeIfAbsent(name + arguments.length, key -> {
            try {
                return find(Class.forName(BRIDGE, true, Hooks.gameLoader()), name, arguments.length);
            } catch (ClassNotFoundException error) {
                throw new IllegalStateException(error);
            }
        });
        return invoke(method, null, arguments);
    }

    private static Method find(Class<?> type, String name, int arguments) {
        for (Method method : type.getDeclaredMethods()) {
            if (method.getName().equals(name) && method.getParameterCount() == arguments) {
                method.setAccessible(true);
                return method;
            }
        }
        throw new IllegalStateException(type.getName() + " has no " + name + " of " + arguments);
    }

    private static Object invoke(Method method, Object of, Object... arguments) {
        try {
            return method.invoke(of, arguments);
        } catch (InvocationTargetException error) {
            throw error.getCause() instanceof RuntimeException ? (RuntimeException) error.getCause()
                    : new IllegalStateException(error.getCause());
        } catch (IllegalAccessException error) {
            throw new IllegalStateException(error);
        }
    }
}
