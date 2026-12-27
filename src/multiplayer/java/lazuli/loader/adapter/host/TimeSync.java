package lazuli.loader.adapter.host;

/**
 * When a guest gets the world time: every {@link #EVERY} ticks, as the official server sends it, at
 * the start of the tick (the time before the world's tick). A jump (a command, a night slept) reaches
 * guests with the next one, as there.
 */
public final class TimeSync {
    public static final int EVERY = 20;

    private TimeSync() {
    }

    /** Whether the host's tick {@code ticks} starts with the time. */
    public static boolean due(long ticks) {
        return ticks % EVERY == 0;
    }
}
