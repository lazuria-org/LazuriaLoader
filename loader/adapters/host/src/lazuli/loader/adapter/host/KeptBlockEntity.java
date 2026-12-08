package lazuli.loader.adapter.host;

/**
 * What a joined client does with a block entity about to be set at a place, while one of the host's
 * block packets applies there. The new block's own callback builds an empty block entity; the
 * original client lets it replace the one already there, which it never removes (a network world
 * skips the old block's removal) and so goes on ticking with its contents. A machine switching
 * between its on and off blocks keeps its block entity on the host, so a joined client keeps it too.
 */
public enum KeptBlockEntity {
    /** Set it, as the game does. */
    SET,
    /** Keep the one already there, of the same kind: the host kept it through the change. */
    KEEP,
    /** Set it, and the one already there, of another kind, leaves the world. */
    REPLACE;

    /**
     * The outcome for {@code incoming} at a place that holds {@code existing} ({@code null} for
     * none), {@code removed} when that one already left the world.
     */
    public static KeptBlockEntity decide(boolean hostPacket, Object existing, boolean removed, Object incoming) {
        if (!hostPacket || existing == null || incoming == null || existing == incoming || removed) {
            return SET;
        }
        return existing.getClass() == incoming.getClass() ? KEEP : REPLACE;
    }
}
