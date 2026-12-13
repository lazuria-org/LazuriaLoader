package lazuli.loader.adapter.stationapi.compat;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * Starts the player's ModLoader before StationAPI freezes its registries ({@link ModLoaderTiming}),
 * called from the game's start. ModLoader's own {@code init} runs, as at its first hook, and the
 * blocks, items and stats it and its mods made get their names in StationAPI's registries
 * ({@link ClassicEntries}) and the numbers are recorded ({@link StationIds}); its game
 * renderer (the proxy that runs its tick hooks) is set again after the game makes its own, where
 * ModLoader would have set it. Without ModLoader, or once it has started, nothing happens.
 */
public final class ModLoaderEarly {
    private static boolean started;

    private ModLoaderEarly() {
    }

    /** Runs ModLoader's {@code init} with the game's class loader, once. */
    public static synchronized void start(Object minecraft) throws ReflectiveOperationException {
        Class<?> modLoader = modLoader(minecraft);
        if (modLoader == null || started) {
            return;
        }
        Field hasInit = modLoader.getDeclaredField("hasInit");
        hasInit.setAccessible(true);
        if (hasInit.getBoolean(null)) {
            return;
        }
        started = true;
        Method init = modLoader.getDeclaredMethod("init");
        init.setAccessible(true);
        init.invoke(null);
        ClassicEntries.name(minecraft.getClass().getClassLoader());
        try {
            StationIds.record(minecraft.getClass().getClassLoader());
        } catch (java.io.IOException error) {
            throw new IllegalStateException("resolver-ids: " + error, error);
        }
    }

    /** Puts ModLoader's renderer proxy back as the game's renderer, when ModLoader started here. */
    public static synchronized void keepRenderer(Object minecraft) throws ReflectiveOperationException {
        if (!started) {
            return;
        }
        ClassLoader loader = minecraft.getClass().getClassLoader();
        Class<?> proxy = Class.forName("EntityRendererProxy", true, loader);
        Class<?> game = Class.forName(ModLoaderTiming.MINECRAFT.replace('/', '.'), false, loader);
        Field renderer = game.getDeclaredField(ModLoaderTiming.RENDERER);
        renderer.setAccessible(true);
        if (!proxy.isInstance(renderer.get(minecraft))) {
            Constructor<?> create = proxy.getConstructor(game);
            renderer.set(minecraft, create.newInstance(minecraft));
        }
    }

    private static Class<?> modLoader(Object minecraft) {
        try {
            return Class.forName("ModLoader", false, minecraft.getClass().getClassLoader());
        } catch (ClassNotFoundException absent) {
            return null;
        }
    }
}
