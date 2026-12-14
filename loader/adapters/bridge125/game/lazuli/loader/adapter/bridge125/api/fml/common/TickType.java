package lazuli.loader.adapter.bridge125.api.fml.common;

/**
 * Forge ModLoader 1.2.5's kinds of tick ({@link ITickHandler}). The bridge runs {@code WORLD} and
 * {@code GAME} at each game tick while a world is open (with {@code WORLDGUI} while a screen is open),
 * and {@code WORLDLOAD} when a world is set ({@link FMLCommonHandler}). {@code RENDER}, {@code GUI} and
 * {@code GUILOAD} are not run.
 */
public enum TickType {
    WORLD, RENDER, GUI, WORLDGUI, WORLDLOAD, GUILOAD, GAME
}
