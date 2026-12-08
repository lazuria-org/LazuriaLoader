package lazuli.loader.adapter.host;

/**
 * When a guest gets the world time: every {@link #EVERY} ticks, as the official server sends it, and
 * within {@link #JUMP_AFTER} ticks of a jump (a command, a mod or a night slept set it), measured
 * against the time last sent and the tick it went out.
 */
public final class TimeSync {
    public static final int EVERY = 20;
    public static final int JUMP_AFTER = 5;

    private TimeSync() {
    }

    /** {@code sentTime} is -1 before the first send. */
    public static boolean due(long ticks, long now, long sentTime, long sentAt) {
        boolean jumped = sentTime >= 0 && now != sentTime + (ticks - sentAt) && ticks - sentAt >= JUMP_AFTER;
        return ticks % EVERY == 0 || jumped;
    }
}
