package lazuli.loader.spi;

import java.util.List;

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
}
