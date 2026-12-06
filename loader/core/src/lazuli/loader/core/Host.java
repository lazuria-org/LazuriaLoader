package lazuli.loader.core;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import lazuli.loader.spi.Environment;

/** What a host (Ornithe, Babric, Lazuli) provides the core. */
public interface Host {
    Environment environment();

    /** The namespace game classes are loaded under. */
    String runtimeNamespace();

    /** The class loader adapters are found in (ServiceLoader). */
    ClassLoader loaderClassLoader();

    /** The class loader that defines game classes. */
    ClassLoader gameLoader();

    /** The Tiny v2 mappings between {@code intermediary} and the side's official names. */
    InputStream intermediaryMappings() throws IOException;

    /** A game class file in the runtime namespace, before any transform, or {@code null}. */
    byte[] gameClassBytes(String runtimeName);

    /** Makes an archive loadable by the game class loader, after the ones added before. */
    void addToClassPath(Path archive);

    /**
     * Whether the host writes every patched game class with its stack map frames computed anew (Mixin
     * does), so a branching hook patch may go into a class of any version.
     */
    default boolean computesFrames() {
        return false;
    }
}
