package lazuria.core;

import lazuria.core.hooks.SiteSet;
import lazuria.core.registry.RegistryTable;
import lazuria.api.LoaderException;
import lazuria.api.Registries;

/**
 * Game registration through the generated accessors {@code registry.entity},
 * {@code registry.tile-entity} and {@code registry.packet}.
 */
final class Registrar implements RegistryTable.GameRegistrar {
    private final SiteSet sites;

    Registrar(SiteSet sites) {
        this.sites = sites;
    }

    @Override
    public void register(Registries.Kind kind, String key, int id, Object handle) {
        switch (kind) {
            case ENTITY:
                sites.access("registry.entity", handle, key, id);
                return;
            case TILE_ENTITY:
                sites.access("registry.tile-entity", handle, key);
                return;
            case PACKET:
                boolean toClient = !key.equals("serverbound");
                boolean toServer = !key.equals("clientbound");
                sites.access("registry.packet", id, toClient, toServer, handle);
                return;
            default:
                throw new LoaderException("registry.kind", kind + " is registered by the game itself");
        }
    }
}
