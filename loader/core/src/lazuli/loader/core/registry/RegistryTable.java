package lazuli.loader.core.registry;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import lazuli.loader.spi.LoaderException;
import lazuli.loader.spi.Registries;

/** The registry facade's table. Game registration of entities, TileEntities and packets is delegated. */
public final class RegistryTable implements Registries {
    /** Performs the game's own registration for the kinds the game does not register itself. */
    public interface GameRegistrar {
        void register(Kind kind, String key, int id, Object handle);
    }

    private final Map<Kind, TreeMap<Integer, Entry>> byId = new EnumMap<>(Kind.class);
    private final Map<Kind, Map<String, Integer>> byKey = new EnumMap<>(Kind.class);
    private final GameRegistrar registrar;

    public RegistryTable(GameRegistrar registrar) {
        this.registrar = registrar;
        for (Kind kind : Kind.values()) {
            byId.put(kind, new TreeMap<>());
            byKey.put(kind, new java.util.HashMap<>());
        }
    }

    @Override
    public synchronized void register(Kind kind, String owner, String key, int requested, Object handle) {
        int id = requested < 0 && kind == Kind.TILE_ENTITY ? firstFree(kind, 0, Integer.MAX_VALUE) : requested;
        Entry taken = byId.get(kind).get(id);
        if (taken != null) {
            throw new LoaderException("registry.conflict", kind + " " + id + " of " + owner + " is taken by "
                    + taken.owner + " (" + taken.key + ")");
        }
        if (kind == Kind.ENTITY || kind == Kind.TILE_ENTITY || kind == Kind.PACKET) {
            registrar.register(kind, key, id, handle);
        }
        byId.get(kind).put(id, new Entry(kind, id, owner, key, handle));
        if (kind != Kind.PACKET) {
            byKey.get(kind).put(key, id);
        }
    }

    @Override
    public synchronized Object lookup(Kind kind, int id) {
        Entry entry = byId.get(kind).get(id);
        return entry == null ? null : entry.handle;
    }

    @Override
    public synchronized int idOf(Kind kind, String key) {
        Integer id = byKey.get(kind).get(key);
        return id == null ? -1 : id;
    }

    @Override
    public synchronized int firstFree(Kind kind, int from, int to) {
        for (int id = from; id <= to; id++) {
            if (!byId.get(kind).containsKey(id)) {
                return id;
            }
        }
        return -1;
    }

    @Override
    public synchronized List<Entry> snapshot() {
        List<Entry> out = new ArrayList<>();
        for (Kind kind : Kind.values()) {
            out.addAll(byId.get(kind).values());
        }
        return Collections.unmodifiableList(out);
    }
}
