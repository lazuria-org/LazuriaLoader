package lazuli.loader.spi;

import java.util.List;
import java.util.SortedMap;

/** Everything the core hands an adapter in {@link Adapter#configure}. */
public interface AdapterContext {
    Environment environment();

    /** The archives this adapter owns, in discovery order. */
    List<Archive> claimed();

    /** Every discovered archive, host-owned ones included, in discovery order. */
    List<Archive> archives();

    /** The id of the adapter that owns the archive, {@code host}, or {@code null} if unclaimed. */
    String ownerOf(Archive archive);

    Transforms transforms();

    Mappings mappings();

    ClassPath classPath();

    EventBus events();

    Registries registries();

    /** Diagnostics whose log lines and findings carry this adapter's id. */
    Diagnostics diagnostics();

    /**
     * An archive built from entries (a merged jar-mod set, a filtered copy), with origin
     * {@code DERIVED}. The core writes it under the cache dir so it can be remapped and added to the
     * class path like any other archive.
     */
    default Archive derive(String fileName, SortedMap<String, byte[]> entries) {
        return derive(fileName, entries, null);
    }

    /** {@link #derive(String, SortedMap)} naming the archive it was made from ({@link Archive#derivedFrom}). */
    default Archive derive(String fileName, SortedMap<String, byte[]> entries, Archive source) {
        throw new UnsupportedOperationException("this core does not derive archives");
    }

    /**
     * {@link #derive(String, SortedMap, Archive)} whose file stores the entries {@code order} names
     * first, in that order ({@link Archive#entryOrder}), as an original archive the derived one
     * stands for did.
     */
    default Archive derive(String fileName, SortedMap<String, byte[]> entries, Archive source,
            java.util.List<String> order) {
        return derive(fileName, entries, source);
    }

    /**
     * A game class file in the runtime namespace as the host loads it, before any transform, or
     * {@code null}. Reading it never defines the class.
     */
    default byte[] gameClassBytes(String runtimeName) {
        throw new UnsupportedOperationException("this core does not read game classes");
    }
}
