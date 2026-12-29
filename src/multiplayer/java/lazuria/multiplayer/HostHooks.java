package lazuria.multiplayer;

import lazuria.api.AdapterContext;

/**
 * The game-linked half of the host adapter, loaded by name once its classes are on the class
 * path. Game objects travel as {@link Object}, so this side names no game class.
 */
public interface HostHooks {
    /** At the end of the game's init: registers the side channel, starts what the settings ask. */
    void started(AdapterContext context, Object minecraft);

    /**
     * A 1.2.5 mod's custom payload: to the host ({@code world} null, site {@code hosting.payload-send}), true when it went
     * out; or from it to each guest that sees the block ({@code hosting.payload-near}), false on one that hosts nobody.
     */
    boolean payloadSend(Object world, int x, int z, String channel, byte[] data);

    /** A packet a connection is about to handle; true when a host has done with it (a Beta mod's, from a guest). */
    boolean packetHandled(Object packet, Object handler);

    /** Runs {@code action} as a guest's own ({@code hosting.as-guest}); false when the player is no guest here. */
    boolean asGuest(Object player, Runnable action);

    /** Once per game tick, after the vanilla tick. */
    void tick(Object minecraft);

    /** A screen about to open; true when it must not open (a menu a guest's action opened). */
    boolean screen(Object minecraft, Object screen);

    /** A joined client's screen is about to take a click pressed (0) or let go (1), or a key (2): true when it took it here. */
    boolean screenInput(Object screen, int kind, int a, int b, int c);

    /** A client's open screen goes: true when its closing code ran here. */
    boolean screenRemoved(Object screen);

    /** A guest's slot packet: true when the loader applied it itself. */
    boolean slotReceived(Object handler, Object packet);

    /** Client: the host tells who rides what; true when this client's own act already made it so. */
    boolean rideReceived(Object packet);

    /** A world about to save; true when it must not ({@code save-off}). */
    boolean saving(Object world);

    /** Whether the world skips ticking this entity: a vehicle a guest rides ticks in the guest's move. */
    boolean skipsEntityTick(Object world, Object entity);

    /** A dedicated host's world opens: loads its start region instead of single player's warm-up; true. */
    Boolean prepareWorld(Object minecraft);

    /** An explosion is about to break its blocks: TRUE when the host did it (and told its guests), else null. */
    Boolean explosionBlocks(Object explosion, Object world);

    /** A dedicated host's world would light itself: TRUE (refused) outside the host's tick, else null. */
    Boolean lightsBetweenTicks();

    /** A dedicated host's chunk cache is asked for a chunk: the empty chunk for one nobody loaded, else null. */
    Object chunk(Object cache, int x, int z);

    /** A world finished saving. */
    void saved(Object world);

    /** A chunk is written to its world's files. */
    void chunkSaved(Object chunk);

    /** The local player sends a chat line; true when the host answered it (the mods' chain must not run). */
    boolean chatSend(Object player, Object text);

    /** A line about to show in the local chat; true when it belongs to a guest whose action runs now. */
    boolean chatLine(Object text);

    /** The game just set which mobs spawn: a dedicated host applies spawn-monsters and spawn-animals. */
    void mobSpawns(Object world);

    /** An entity event ({@code World.doEntityEvent}). */
    void entityEvent(Object world, Object entity, byte event);

    /** A block event ({@code World.addBlockEvent}). */
    void blockEvent(Object world, int x, int y, int z, int type, int data);

    /**
     * A world this client is about to switch to ({@code null}: leaving the world), with the progress
     * message and the player the game moves along; true when the game must not switch (a guest of
     * this host changes dimension instead, or the host switched the game to its own world).
     */
    boolean worldSet(Object minecraft, Object world, Object message, Object player);

    /** Another player arrives in this guest's world; true when the hook spawned it. */
    boolean addPlayer(Object handler, Object packet);

    /** The game is about to stop mining because no button is held; true keeps a scripted dig going. */
    boolean holdMining();

    /** A login request this client is about to send. */
    void loginRequest(Object packet);

    /** A joined client's own code changes a block; true when it must not (the host's world decides). */
    boolean localBlockChange(Object world, int x, int y, int z);

    /**
     * An entity joins a joined client's world; true when its own code spawned it (the host runs that
     * code too and sends what it spawned), so the world must not take it.
     */
    boolean localSpawn(Object world, Object entity);

    /** A packet's entity is being put in a client's world; null once it was. */
    void forcing(Object entity);

    /** The host's block or blocks packet starts ({@code true}) or ends applying on a joined client. */
    void blockPacket(boolean begin);

    /**
     * A block entity is about to be set at a place of a joined client's world; true when it must not
     * be (the block entity the host kept through that block change stays).
     */
    boolean blockEntitySet(Object world, int x, int y, int z, Object blockEntity);

    /** The local player's own action (mining, use) or a block event starts ({@code true}) or ends. */
    void predicting(boolean begin);

    /** A positional sound in a world; true when the world must not play it (a guest's replay: that guest's only). */
    boolean sound(Object world, double x, double y, double z, Object name, float volume, float pitch);

    /** A world write during a guest's replay of a tick hook; true when the world must not keep it. */
    boolean replayMuted();

    /** An entity spawning; true when a guest's replay spawns it and it is not that player's own. */
    boolean replaySpawn(Object entity);

    /** An entity being removed; true when a guest's replay removes what is not its own. */
    boolean replayRemove(Object entity);

    /** A sound at an entity; true when a guest's replay plays it (it goes to that guest only). */
    boolean replaySound(Object entity, Object name, float volume, float pitch);

    /** An entity starts ({@code on}) or ends a step on a block; a guest's replay keeps the step's world work. */
    void replayStep(Object entity, boolean on);

    /** A player starts ({@code on}) or ends a touch of an entity; a guest's replay keeps the touch's world work. */
    void replayCollide(Object player, boolean on);

    /** A player asks the world whether it may change the block at x, z (a bucket does); true when it may not. */
    boolean spawnProtected(Object world, Object player, int x, int z);

    /** This client's own player begins its tick, or is about to tell the host where it is. */
    void ownTick(Object player, boolean begin);

    /** The client's random display ticks around its player start ({@code true}) or end. */
    void displayTicks(boolean begin);

    /** Whether a running host keeps this world, for its guests or as its own. */
    boolean keepsWorld(Object world);
}
