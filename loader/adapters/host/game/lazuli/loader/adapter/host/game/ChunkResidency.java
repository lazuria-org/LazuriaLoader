package lazuli.loader.adapter.host.game;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import lazuli.loader.hooks.b173.Access;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Vec3i;
import net.minecraft.world.World;
import net.minecraft.world.chunk.ChunkCache;

/**
 * Which chunks a dedicated host keeps loaded, as the official server's player manager and chunk cache
 * do (rule {@code chunks.residency}). A chunk a guest's square takes in is loaded; when the last
 * guest's square lets it go it is queued for unloading, unless it lies within 128 blocks of the spawn,
 * and the world's tick unloads up to 100 queued chunks. A chunk nobody loaded reads as the empty chunk
 * (air, every write lost) instead of loading, as there; the start region stays. With
 * {@code host.load-any-chunk} on (a world-building run) any chunk asked for loads, as in single player.
 */
final class ChunkResidency {
    private static final int SPAWN = 128;
    private static final Map<World, Map<Long, Integer>> HOLDERS = new IdentityHashMap<>();
    /** True while the host loads a chunk itself: the load goes through. */
    private static boolean loading;

    private ChunkResidency() {
    }

    /** A guest's square takes in the chunk: loaded now, and held. */
    static void hold(World world, int x, int z) {
        HOLDERS.computeIfAbsent(world, w -> new HashMap<>()).merge(ChunkView.key(x, z), 1, Integer::sum);
        load(world, x, z);
    }

    /** A guest's square lets the chunk go: the last one queues it for unloading, outside the spawn area. */
    static void release(World world, int x, int z) {
        Map<Long, Integer> held = HOLDERS.get(world);
        Integer n = held == null ? null : held.get(ChunkView.key(x, z));
        if (n == null) {
            return;
        }
        if (n > 1) {
            held.put(ChunkView.key(x, z), n - 1);
            return;
        }
        held.remove(ChunkView.key(x, z));
        // the official chunk watcher goes with its last player, and its changes not yet sent with it (rule blocks.changes)
        Realms.Realm realm = Host.running == null ? null : Host.running.realms.of(world);
        if (realm != null) {
            realm.changes.drop(ChunkView.key(x, z));
        }
        if (Host.running == null || Host.running.hidden == null) {
            return; // a LAN host's own player still sees around it: its unloader decides
        }
        Vec3i spawn = world.getSpawnPoint();
        int dx = x * 16 + 8 - spawn.x;
        int dz = z * 16 + 8 - spawn.z;
        if ((dx < -SPAWN || dx > SPAWN || dz < -SPAWN || dz > SPAWN) && world.getChunkSource() instanceof ChunkCache) {
            unloading(world).add(ChunkPos.toInt(x, z));
        }
    }

    /**
     * Runs a trip to another dimension with the chunks it asks for loaded, as the official server lets its
     * portal forcer load them (rule {@code chunks.residency}): read as empty, the forcer's column of air
     * never ends and the host hung.
     */
    static void loadingWhile(Runnable trip) {
        boolean was = loading;
        loading = true;
        try {
            trip.run();
        } finally {
            loading = was;
        }
    }

    /** Loads a chunk on the host's own behalf (a square, a login's place). */
    static void load(World world, int x, int z) {
        boolean was = loading;
        long before = loadingKey;
        loading = true;
        loadingKey = ChunkView.key(x, z);
        try {
            world.getChunkSource().loadChunk(x, z);
        } finally {
            loading = was;
            loadingKey = before;
        }
    }

    /** The chunk the host is loading for a guest's square, or {@link Long#MIN_VALUE}: its load's changes are its data. */
    private static long loadingKey = Long.MIN_VALUE;

    static boolean loadingChunk(long key) {
        return loadingKey == key;
    }

    /**
     * The chunk the game asks a dedicated host's cache for: null to let the cache answer (a loaded
     * chunk, or one the host loads), else the cache's empty chunk.
     */
    static Object get(Object cache, int x, int z) {
        ChunkCache c = (ChunkCache) cache;
        if (loading || c.hasChunk(x, z) || Host.running == null || Host.running.settings.loadAnyChunk) {
            return null;
        }
        return Access.chunk_cache_empty(c);
    }

    @SuppressWarnings("unchecked")
    private static Set<Integer> unloading(World world) {
        return (Set<Integer>) Access.world_chunks_to_unload(world.getChunkSource());
    }
}
