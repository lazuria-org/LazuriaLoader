package lazuria.multiplayer.rules;

/**
 * The lines of the log a guest's client can have the host write, where the official server has none (rule
 * {@code log.guest-lines}): so many in a minute, then one that says the rest is left out. A client that said each tick, a
 * hundred times, that it has another menu open filled the disk. One guest's.
 */
public final class GuestLines {
    static final int LINES = 20;
    static final long MINUTE = 1200;
    private long since = Long.MIN_VALUE;
    private int written;

    /** The line to write at that tick for this one, or null for none. */
    public String next(String guest, String line, long tick) {
        if (since == Long.MIN_VALUE || tick - since >= MINUTE) {
            since = tick;
            written = 0;
        }
        written = Math.min(written + 1, LINES + 1);
        return written < LINES ? line : written == LINES ? "more of this kind about " + guest + " is left out for a minute"
                : null;
    }
}
