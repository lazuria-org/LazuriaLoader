package lazuli.loader.adapter.host;

import lazuli.loader.spi.AdapterContext;

/**
 * The game-linked half of the host adapter, loaded by name once its classes are on the class
 * path. Game objects travel as {@link Object}, so this side names no game class.
 */
public interface HostHooks {
    /** At the end of the game's init: registers the side channel, starts what the settings ask. */
    void started(AdapterContext context, Object minecraft);

    /** Once per game tick, after the vanilla tick. */
    void tick(Object minecraft);

    /** A screen about to open; true when it must not open (a menu a guest's action opened). */
    boolean screen(Object minecraft, Object screen);

    /** A world about to save. */
    void saving(Object world);

    /** An entity event ({@code World.doEntityEvent}). */
    void entityEvent(Object world, Object entity, byte event);

    /** A block event ({@code World.addBlockEvent}). */
    void blockEvent(Object world, int x, int y, int z, int type, int data);

    /** A world this client is about to switch to ({@code null}: leaving the world). */
    void worldSet(Object minecraft, Object world);

    /** Another player arrives in this guest's world; true when the hook spawned it. */
    boolean addPlayer(Object handler, Object packet);

    /** The game is about to stop mining because no button is held; true keeps a scripted dig going. */
    boolean holdMining();

    /** A login request this client is about to send. */
    void loginRequest(Object packet);
}
