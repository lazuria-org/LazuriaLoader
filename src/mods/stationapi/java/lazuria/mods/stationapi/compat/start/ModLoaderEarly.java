package lazuria.mods.stationapi.compat.start;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import lazuria.mods.stationapi.compat.blocks.ClassicBlockItems;
import lazuria.mods.stationapi.compat.blocks.ClassicEntries;
import lazuria.mods.stationapi.compat.blocks.StationIds;
import lazuria.mods.stationapi.compat.textures.ClassicSprites;

/**
 * Starts the player's ModLoader before StationAPI freezes its registries ({@link ModLoaderTiming}),
 * called from the game's start. ModLoader's own {@code init} runs, as at its first hook, and the
 * blocks, items and stats it and its mods made get their names in StationAPI's registries
 * ({@link ClassicEntries}) and the numbers are recorded ({@link StationIds}); the
 * game renderer it and its mods left (the proxies that run their tick and screen hooks) is set again
 * after the game makes its own, as ModLoader alone starts after that. Without ModLoader, or once it has started, nothing happens.
 */
public final class ModLoaderEarly {
    private static final String TEXT_RENDERER = "f_21497584";
    private static final String OPTIONS = "f_58088711";
    private static final String TEXTURES = "f_45465196";
    private static boolean started;
    private static Object renderer;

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
        textRenderer(minecraft);
        Method init = modLoader.getDeclaredMethod("init");
        init.setAccessible(true);
        init.invoke(null);
        openRegistries(minecraft);
        ClassicEntries.name(minecraft.getClass().getClassLoader());
        ClassicBlockItems.link(minecraft.getClass().getClassLoader());
        ClassicSprites.listen(minecraft.getClass().getClassLoader());
        try {
            StationIds.record(minecraft.getClass().getClassLoader());
        } catch (java.io.IOException error) {
            throw new IllegalStateException("resolver-ids: " + error, error);
        }
        renderer = rendererField(minecraft).get(minecraft);
    }

    /**
     * Tells the other adapters StationAPI's registries still take entries ({@code registries.open}): the 1.2.5
     * bridge starts its mods here, as ModLoader's, where it would start them after the freeze.
     */
    private static void openRegistries(Object minecraft) throws ReflectiveOperationException {
        Class.forName("lazuria.core.Hooks", true, minecraft.getClass().getClassLoader())
                .getMethod("fire", String.class, Object[].class).invoke(null, "registries.open", new Object[] {minecraft});
    }

    /**
     * The game's text renderer, made as the game makes it, when ModLoader starts before the game does: at
     * ModLoader's own start the game had one, and a mod that draws or measures text while it loads (a
     * button made in its constructor, which Translated Legacy measures) needs it. The game makes its own
     * right after, as it always does.
     */
    private static void textRenderer(Object minecraft) throws ReflectiveOperationException {
        ClassLoader loader = minecraft.getClass().getClassLoader();
        Class<?> game = Class.forName(ModLoaderTiming.MINECRAFT.replace('/', '.'), false, loader);
        Field text = game.getDeclaredField(TEXT_RENDERER);
        text.setAccessible(true);
        if (text.get(minecraft) != null) {
            return;
        }
        Field options = game.getDeclaredField(OPTIONS);
        Field textures = game.getDeclaredField(TEXTURES);
        options.setAccessible(true);
        textures.setAccessible(true);
        Constructor<?> make = text.getType().getConstructor(options.getType(), String.class, textures.getType());
        text.set(minecraft, make.newInstance(options.get(minecraft), "/font/default.png", textures.get(minecraft)));
    }

    /**
     * Puts the renderer ModLoader and its mods left back as the game's renderer, when ModLoader started here: a
     * mod's proxy over ModLoader's own (OverrideAPI's, which gives other mods' buttons to a screen) as well.
     */
    public static synchronized void keepRenderer(Object minecraft) throws ReflectiveOperationException {
        if (!started || renderer == null) {
            return;
        }
        Field field = rendererField(minecraft);
        if (field.get(minecraft).getClass() != renderer.getClass()) {
            field.set(minecraft, again(renderer, field.getDeclaringClass(), minecraft));
        }
        renderer = null;
    }

    /** A new renderer of {@code kept}'s class, made with the game as it is now; {@code kept} where its class has no such constructor. */
    public static Object again(Object kept, Class<?> game, Object minecraft) throws ReflectiveOperationException {
        try {
            Constructor<?> create = kept.getClass().getDeclaredConstructor(game);
            create.setAccessible(true);
            return create.newInstance(minecraft);
        } catch (NoSuchMethodException other) {
            return kept;
        }
    }

    private static Field rendererField(Object minecraft) throws ReflectiveOperationException {
        Class<?> game = Class.forName(ModLoaderTiming.MINECRAFT.replace('/', '.'), false,
                minecraft.getClass().getClassLoader());
        Field field = game.getDeclaredField(ModLoaderTiming.RENDERER);
        field.setAccessible(true);
        return field;
    }

    private static Class<?> modLoader(Object minecraft) {
        try {
            return Class.forName("ModLoader", false, minecraft.getClass().getClassLoader());
        } catch (ClassNotFoundException absent) {
            return null;
        }
    }
}
