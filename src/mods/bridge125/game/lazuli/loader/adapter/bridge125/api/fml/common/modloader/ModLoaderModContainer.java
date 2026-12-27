package lazuli.loader.adapter.bridge125.api.fml.common.modloader;

import java.util.IdentityHashMap;
import java.util.Map;
import lazuli.loader.adapter.bridge125.api.fml.common.ModContainer;
import lazuli.loader.adapter.bridge125.api.fml.common.ModMetadata;

/** Forge ModLoader's container of a ModLoader mod: one per mod the bridge loads. */
public class ModLoaderModContainer implements ModContainer {
    private static final Map<BaseMod, ModLoaderModContainer> CONTAINERS = new IdentityHashMap<>();
    private final BaseMod mod;
    private final ModMetadata metadata = new ModMetadata();

    private ModLoaderModContainer(BaseMod mod) {
        this.mod = mod;
        String type = mod.getClass().getName();
        metadata.modId = type.substring(type.lastIndexOf('.') + 1);
        metadata.name = mod.getName();
    }

    /** The container of a mod the bridge loads (every 1.2.5 mod is one). */
    public static synchronized ModContainer findContainerFor(BaseMod mod) {
        ModLoaderModContainer container = CONTAINERS.get(mod);
        if (container == null) {
            container = new ModLoaderModContainer(mod);
            CONTAINERS.put(mod, container);
        }
        return container;
    }

    @Override
    public String getName() {
        return mod.getName();
    }

    @Override
    public String getVersion() {
        return mod.getVersion();
    }

    @Override
    public ModMetadata getMetadata() {
        return metadata;
    }
}
