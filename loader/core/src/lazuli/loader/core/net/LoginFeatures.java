package lazuli.loader.core.net;

/**
 * Loader features a client asks for at login. The original login request carries a seed field the
 * server ignores; a lazuli-loader client writes {@link #PREFIX} ("Lazuli") into its high 48 bits and
 * one bit per feature into the low 16. A server grants a feature only to a connection that asked.
 */
public final class LoginFeatures {
    /** "Lazuli" in the high 48 bits. */
    public static final long PREFIX = 0x4C617A756C690000L;
    private static final long PREFIX_MASK = 0xFFFFFFFFFFFF0000L;
    /** Block ids above 255 on a side channel. */
    public static final int WIDE_IDS = 1;
    /** Guest of a hosted world: registry check, block entity and entity state, menus. */
    public static final int HOST_SYNC = 2;

    private LoginFeatures() {
    }

    /** The seed with {@code feature} added; any seed without the prefix is replaced. */
    public static long request(long seed, int feature) {
        long base = (seed & PREFIX_MASK) == PREFIX ? seed : PREFIX;
        return base | (feature & 0xFFFFL);
    }

    /** Whether the seed carries the prefix and {@code feature}. */
    public static boolean asked(long seed, int feature) {
        return (seed & PREFIX_MASK) == PREFIX && (seed & feature & 0xFFFFL) == feature;
    }
}
