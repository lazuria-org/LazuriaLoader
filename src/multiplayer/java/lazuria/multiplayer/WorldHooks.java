package lazuria.multiplayer;

import lazuria.multiplayer.modcode.ModQuietSets;

/** The game's side of what mods do in a host's world ({@link WorldSites}), loaded with the game. */
public interface WorldHooks {
    /** Runs a block entity's tick on a host; false when the world shall run it itself. */
    boolean blockEntityRuns(Object blockEntity);

    /** Runs an entity's tick ({@code rides}: its tick on a mount) on a host; false when the world shall itself. */
    boolean entityRuns(Object entity, boolean rides);

    /** The world chose the chunks near its players to tick at random (rule {@code chunks.kept-by-mod}). */
    void tickingChunks(Object world);

    /** What a mod's quiet set of a block does in its place. */
    ModQuietSets.Setter quietSetter();
}
