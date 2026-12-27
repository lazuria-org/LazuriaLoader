package lazuli.loader.spi;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

/** A read-only mod archive the core discovered, or one an adapter derived from it. */
public interface Archive {
    /** Where the core found the archive. */
    enum Origin {
        /** Listed in {@code jarmods.list}, in install order. */
        JARMODS,
        /** A file in {@code mods/}. */
        MODS,
        /** A host-owned mod (a Fabric mod on Ornithe); never offered to {@code classify}. */
        HOST,
        /** Derived by the core or an adapter (a remapped copy, a merged overlay). */
        DERIVED
    }

    /** The file name, or a derived name such as {@code mod.zip@official>intermediary}. */
    String fileName();

    /** The file on disk; a derived archive's cache file. */
    Path path();

    /** Lower-case hex SHA-256 of the file bytes. */
    String sha256();

    Origin origin();

    /** The position in its origin's order: jar-mod install order, or sorted {@code mods/} order. */
    int order();

    /** Every entry name that is not a directory, in {@code String.compareTo} order. */
    List<String> entries();

    /**
     * Every entry name that is not a directory, in the order the archive file stores them: the order
     * code that walks the archive with a zip reader sees. A derived archive keeps the order it was
     * given, then the rest by name.
     */
    default List<String> entryOrder() {
        return entries();
    }

    boolean has(String entry);

    /** The entry's bytes; throws {@link java.io.FileNotFoundException} for a missing entry. */
    byte[] read(String entry) throws IOException;

    /**
     * For a {@code DERIVED} archive, the archive it was made from (a remap's input, or the source an
     * adapter named in {@link AdapterContext#derive(String, java.util.SortedMap, Archive)}); else {@code null}.
     */
    default Archive derivedFrom() {
        return null;
    }
}
