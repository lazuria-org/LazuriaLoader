package lazuria.core;

import lazuria.api.Event;
import lazuria.api.LoaderException;
import lazuria.api.Mappings;

/**
 * The static entry the generated dispatchers call, and the stable entry an external driver (the
 * Worldline lockstep driver) calls where it replaces a method that holds a site.
 */
public final class Hooks {
    private static volatile LoaderCore core;

    private Hooks() {
    }

    static void install(LoaderCore booted) {
        core = booted;
    }

    /** Fires an event through the booted core. Lifecycle events fire first at the init site. */
    public static Event fire(String id, Object... args) {
        return require().fire(id, args);
    }

    /** Whether a core booted in this class loader. */
    public static boolean booted() {
        return core != null;
    }

    /** Whether the core injected the site: a driver that replaces its method calls it only then. */
    public static boolean injected(String id) {
        return core != null && core.injected(id);
    }

    public static Mappings mappings() {
        return require().mappings();
    }

    public static ClassLoader gameLoader() {
        return require().gameLoader();
    }

    private static LoaderCore require() {
        LoaderCore booted = core;
        if (booted == null) {
            throw new LoaderException("core.not-booted", "a hook fired before the lazuria-loader core booted");
        }
        return booted;
    }
}
