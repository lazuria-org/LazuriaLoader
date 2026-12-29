package lazuria.multiplayer.modcode;

import java.lang.reflect.Modifier;
import java.util.function.Predicate;

/**
 * A class a host names to a client that joined it (rule {@code guest.host-classes}). A mod's entity it never registered has
 * no number, so its spawn names its class. The client looked up whatever name came, which ran that class's own start, and
 * tried its constructors before it saw that it was no entity. The class is found without running any of it, and is built only
 * when it is what the message is for: a mod's, of that kind.
 */
public final class HostNamed {
    private HostNamed() {
    }

    /** The class of that name, not started yet, or null when it is none of {@code kind} that {@code mods} says is a mod's. */
    public static Class<?> kind(String name, Class<?> kind, Predicate<Class<?>> mods, ClassLoader loader) {
        try {
            Class<?> type = Class.forName(name, false, loader);
            return kind.isAssignableFrom(type) && !Modifier.isAbstract(type.getModifiers()) && mods.test(type) ? type : null;
        } catch (ClassNotFoundException | LinkageError none) {
            return null;
        }
    }
}
