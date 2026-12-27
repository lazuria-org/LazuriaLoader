package lazuli.loader.spi;

import java.nio.file.Path;

/** What the host tells the core and the adapters about the running game. */
public interface Environment {
    /** The game version id, such as {@code b1.7.3} or {@code 1.2.5}. */
    String gameVersion();

    Side side();

    /** The host id: {@code ornithe}, {@code babric} or {@code lazuli}. */
    String host();

    /** The game directory (the run directory of a server, {@code .minecraft} of a client). */
    Path gameDir();

    /** {@code <gameDir>/mods}. */
    Path modsDir();

    /** {@code <gameDir>/config}. */
    Path configDir();

    /** {@code <gameDir>/.lazuli}: remapped archives and other derived files, never shipped. */
    Path cacheDir();

    /**
     * A loader setting: the system property {@code lazuli.loader.<key>}, else the key in
     * {@code <configDir>/lazuli-loader.properties}, else {@code fallback}.
     */
    String property(String key, String fallback);
}
