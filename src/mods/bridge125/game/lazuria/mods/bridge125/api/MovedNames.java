package lazuria.mods.bridge125.api;

/**
 * Class names a 1.2.5 mod makes or reads while it runs, when a classic mod's classes made the 1.2.5 ones move
 * (docs/resolver/classes.md, "Class ownership"; rule {@code classes.era125-asked}). The translation moves the names it
 * can read in the mod's code; a name the mod builds (IC2's {@code "ic2." + part + ".SubModule"}) is looked up here at
 * its new place first, and a moved mod class says the name the mod's own constants now spell (Railcraft looks for
 * {@code mod_IC2} by its simple name).
 */
public final class MovedNames {
    private static final String MOVED = "era125.";

    private MovedNames() {
    }

    public static Class<?> forName(String name) throws ClassNotFoundException {
        return forName(name, true, MovedNames.class.getClassLoader());
    }

    public static Class<?> forName(String name, boolean initialize, ClassLoader loader) throws ClassNotFoundException {
        return Class.forName(now(name, loader), initialize, loader);
    }

    public static Class<?> loadClass(ClassLoader loader, String name) throws ClassNotFoundException {
        return loader.loadClass(now(name, loader));
    }

    /** {@code type.getSimpleName()}, or a moved mod class's whole name when it stood in no package. */
    public static String simpleName(Class<?> type) {
        String name = type.getName();
        return name.startsWith(MOVED) && name.indexOf('.', MOVED.length()) < 0 && name.indexOf('$') < 0 ? name
                : type.getSimpleName();
    }

    private static String now(String name, ClassLoader loader) {
        if (name == null || loader == null || name.startsWith(MOVED) || name.startsWith("[") || name.startsWith("java.")) {
            return name;
        }
        try {
            return Class.forName(MOVED + name, false, loader).getName();
        } catch (ClassNotFoundException stayed) {
            return name;
        }
    }
}
