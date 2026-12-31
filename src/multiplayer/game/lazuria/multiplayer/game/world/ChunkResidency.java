package lazuria.multiplayer.game.world;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import lazuria.hooks.b173.Access;
import lazuria.multiplayer.game.server.Host;
import lazuria.multiplayer.game.server.Realms;
import lazuria.multiplayer.rules.OwnLoads;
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
public final class ChunkResidency {
    private static final int SPAWN = 128;
    private static final Map<World, Map<Long, Integer>> HOLDERS = new IdentityHashMap<>();
    /** The host's own loads, per thread: only the loading thread's reads load (a mod thread's get the empty chunk). */
    private static final OwnLoads LOADS = new OwnLoads();

    private ChunkResidency() {
    }

    /** A guest's square takes in the chunk: loaded now, and held. */
    static void hold(World world, int x, int z) {
        HOLDERS.computeIfAbsent(world, w -> new HashMap<>()).merge(ChunkView.key(x, z), 1, Integer::sum);
        load(world, x, z);
    }

    /** Keep a plugin travel check from leaking a distant chunk if the destination is blocked. */
    public static boolean checkColumn(World world, int x, int z, java.util.function.BooleanSupplier check) {
        if (world.isChunkLoaded(x, 64, z)) return check.getAsBoolean();
        int cx = x >> 4, cz = z >> 4;
        try {
            hold(world, cx, cz);
            return check.getAsBoolean();
        } finally {
            release(world, cx, cz);
        }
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
        if (held.isEmpty()) {
            HOLDERS.remove(world);
        }
        // the official chunk watcher goes with its last player, and its changes not yet sent with it (rule blocks.changes)
        Realms.Realm realm = Host.running == null ? null : Host.running.realms.of(world);
        if (realm != null) {
            realm.changes.drop(ChunkView.key(x, z));
        }
        if (Host.running == null || Host.running.hidden == null) {
            return; // a LAN host's own player still sees around it: its unloader decides
        }
        if (!KeptChunks.keeps(world, x, z)) {
            unload(world, x, z);
        }
    }

    /** No square or anchor can outlive the world it held open. */
    public static void forget(World world) {
        HOLDERS.remove(world);
        KeptChunks.forget(world);
    }

    /** Whether a guest's square holds the chunk. */
    static boolean held(World world, long key) {
        Map<Long, Integer> held = HOLDERS.get(world);
        return held != null && held.containsKey(key);
    }

    /** Queues a chunk nobody holds for unloading, outside the spawn area. */
    static void unload(World world, int x, int z) {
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
    public static void loadingWhile(Runnable trip) {
        LOADS.beginKeeping();
        try {
            trip.run();
        } finally {
            LOADS.end();
        }
    }

    /** The trips begun in the guest's act that runs, on the game's own thread. */
    private static int trips;

    /**
     * A guest's act sends it to another dimension, whoever asked for it: from here to the act's end the chunks it asks
     * for load, as in a portal's trip (rule {@code chunks.any-trip}). A mod that sends a player itself, as the Aether
     * does with one that falls out of it, searches for a place to arrive too, and in chunks that read as air it never
     * ended: the host stood still.
     */
    public static void tripBegins() {
        LOADS.beginKeeping();
        trips++;
    }

    public static int trips() {
        return trips;
    }

    /** The act is over: its trips are too. */
    public static void tripsEnd(int before) {
        for (; trips > before; trips--) {
            LOADS.end();
        }
    }

    /** Loads a chunk on the host's own behalf (a square, a login's place). */
    public static void load(World world, int x, int z) {
        LOADS.begin(ChunkView.key(x, z));
        try {
            world.getChunkSource().loadChunk(x, z);
        } finally {
            LOADS.end();
        }
    }

    /** Whether this thread is loading the chunk for a guest's square: its load's changes are its data. */
    static boolean loadingChunk(long key) {
        return LOADS.loadingChunk(key);
    }

    /**
     * A chunk the game asks a dedicated host's cache for and that is not loaded: null to let the cache load it (one
     * the host loads), else the cache's empty chunk.
     */
    public static Object get(Object cache, int x, int z) {
        ChunkCache c = (ChunkCache) cache;
        if (LOADS.loading() || Host.running == null || Host.running.settings.loadAnyChunk) {
            return null;
        }
        return Access.chunk_cache_empty(c);
    }

    @SuppressWarnings("unchecked")
    private static Set<Integer> unloading(World world) {
        return (Set<Integer>) Access.world_chunks_to_unload(world.getChunkSource());
    }
}
