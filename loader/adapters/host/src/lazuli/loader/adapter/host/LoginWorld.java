package lazuli.loader.adapter.host;

import java.util.function.IntFunction;

/**
 * The world a guest logs in to: the one of the dimension its player was saved in, as the official
 * server loads it, or the home world when the host has no such world (or keeps the Nether off). The
 * login's time and rain are that world's, never the home world's.
 */
public final class LoginWorld {
    public static final int NETHER = -1;

    private LoginWorld() {
    }

    /** {@code realms} gives the world of another dimension, or null when the host has none. */
    public static <W> W of(int saved, int homeDimension, W home, IntFunction<W> realms, boolean allowNether) {
        if (saved == homeDimension) {
            return home;
        }
        if (saved == NETHER && !allowNether) {
            return home;
        }
        W world = realms.apply(saved);
        return world == null ? home : world;
    }
}
