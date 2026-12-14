package lazuli.loader.adapter.bridge125.api.fml.common.modloader;

/**
 * Forge ModLoader's view of a ModLoader mod, which Forge 1.2.5's {@code BaseMod} implements: a mod
 * hands itself to FML as one ({@link ModLoaderModContainer#findContainerFor}).
 */
public interface BaseMod {
    String getName();

    String getVersion();

    String getPriorities();

    void load();

    void modsLoaded();
}
