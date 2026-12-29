package lazuria.multiplayer.game.world;

import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import lazuria.core.Hooks;
import lazuria.hooks.b173.Access;
import lazuria.multiplayer.game.server.Host;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;

/**
 * Chunks a 1.2.5 mod keeps loaded on a dedicated host with nobody near (rule {@code chunks.kept-by-mod}): Forge asks its
 * chunk load handlers before a chunk unloads, and lets them add chunks to those the world ticks at random. Railcraft's
 * world anchor and anchor cart are such handlers; Beta asks nobody, and the machines beside an anchor stood still as
 * soon as the last player had left. A kept chunk is asked for again now and then, and unloads once its mod lets it.
 */
public final class KeptChunks {
    /** Asked with a chunk: true while a mod keeps it. */
    private static final String KEPT = "hosting.chunk-kept";
    /** Told with a world and the set of chunks it ticks at random, which a mod's kept ones join. */
    private static final String ACTIVE = "hosting.active-chunks";
    private static final int ASKED = 100;
    private static final Map<World, Set<Long>> LEFT = new IdentityHashMap<>();

    private KeptChunks() {
    }

    /** The last guest let the chunk go: whether a mod keeps it all the same. */
    static boolean keeps(World world, int x, int z) {
        if (!world.getChunkSource().hasChunk(x, z)
                || !Boolean.TRUE.equals(Hooks.fire(KEPT, world.getChunkAt(x, z)).result())) {
            return false;
        }
        LEFT.computeIfAbsent(world, w -> new LinkedHashSet<>()).add(ChunkView.key(x, z));
        return true;
    }

    static void forget(World world) {
        LEFT.remove(world);
    }

    /** Each tick of the host. */
    public static void tick(Host host) {
        if (LEFT.isEmpty() || host.ticks % ASKED != 0) {
            return;
        }
        for (Map.Entry<World, Set<Long>> world : LEFT.entrySet()) {
            for (Iterator<Long> kept = world.getValue().iterator(); kept.hasNext();) {
                long key = kept.next();
                int x = (int) (key >> 32);
                int z = (int) key;
                if (ChunkResidency.held(world.getKey(), key)) {
                    kept.remove(); // a guest came back: its square holds the chunk
                } else if (!keeps(world.getKey(), x, z)) {
                    kept.remove();
                    ChunkResidency.unload(world.getKey(), x, z);
                }
            }
        }
    }

    /** The world chose the chunks near its players to tick at random: a mod's loaded ones too. */
    @SuppressWarnings("unchecked")
    public static void active(World world) {
        if (Host.running == null || !Host.running.settings.dedicated() || Host.running.realms.of(world) == null) {
            return;
        }
        Set<Object> chunks = (Set<Object>) Access.world_ticked_chunks(world);
        Hooks.fire(ACTIVE, world, chunks);
        chunks.removeIf(chunk -> chunk instanceof ChunkPos && !world.getChunkSource().hasChunk(((ChunkPos) chunk).x,
                ((ChunkPos) chunk).z));
    }
}
