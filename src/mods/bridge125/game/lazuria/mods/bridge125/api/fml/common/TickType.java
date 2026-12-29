package lazuria.mods.bridge125.api.fml.common;

/**
 * Forge ModLoader 1.2.5's kinds of tick ({@link ITickHandler}). The bridge runs {@code WORLD} while unpaused and
 * {@code GAME} at each game tick while a world is open (with {@code WORLDGUI} while a screen is open),
 * {@code WORLDLOAD} when a world is set, and {@code RENDER} and {@code GUI} around each drawn frame
 * ({@link FMLCommonHandler}). {@code GUILOAD} is not run.
 */
public enum TickType {
    WORLD, RENDER, GUI, WORLDGUI, WORLDLOAD, GUILOAD, GAME
}
