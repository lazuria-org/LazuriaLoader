package lazuria.multiplayer.game.world;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import lazuria.hooks.b173.Access;
import lazuria.multiplayer.game.guest.GuestPlayer;
import lazuria.multiplayer.game.server.Host;
import lazuria.multiplayer.game.server.Realms;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Vec3i;
import net.minecraft.world.ScheduledTick;
import net.minecraft.world.World;
import net.minecraft.world.chunk.ChunkCache;
import net.minecraft.world.chunk.WorldChunk;

/**
 * Unloads chunks single player would only keep as frozen terrain, so a host's memory does not grow
 * with the area guests explore. Single player never unloads a chunk in a session, and it random-ticks
 * only chunks near a player, so a chunk outside every player's view holding no block entity, no
 * entity and no scheduled tick changes in no way while it stays loaded there: saving and reloading it
 * is unobservable. Those chunks (and, in the home world, outside the official server's 128-block
 * spawn area) are queued once a second in the cache's own unload set; the cache unloads up to 100 a
 * tick, saving each. Chunks with a block entity, an entity or a pending tick stay, as in single player.
 *
 * <p>Single player's chunk cache loads any chunk asked for, where the official server's answers an
 * unloaded chunk with its empty chunk. So after an unload, a removed block entity left in the world's
 * list is swept out here: the world's own cleanup would ask for its chunk, reload it and delete the
 * block entity it had just loaded, and the next look-up would rebuild it through the block.
 */
public final class ChunkUnloader {
    private static final int SPAWN = 128;
    private static final int RENDER = 17;

    private ChunkUnloader() {
    }

    public static void tick(Host host) {
        if (!host.settings.unloadChunks) {
            return;
        }
        for (Realms.Realm r : host.realms.all()) {
            sweep(r.world);
            // a dedicated host unloads as the official server ({@link ChunkResidency})
            if (host.hidden == null && host.ticks % 20 == 0) {
                queue(host, r.world, r.world == host.realms.home.world);
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static void queue(Host host, World world, boolean home) {
        if (!(world.getChunkSource() instanceof ChunkCache)) {
            return;
        }
        ChunkCache cache = (ChunkCache) world.getChunkSource();
        List<int[]> keep = new ArrayList<>();
        for (Object o : world.players) {
            PlayerEntity p = (PlayerEntity) o;
            int radius = p instanceof GuestPlayer ? host.settings.viewDistance + 1 : RENDER;
            keep.add(new int[] {(int) Math.floor(p.x) >> 4, (int) Math.floor(p.z) >> 4, radius});
        }
        Set<Integer> ticking = ticking(world);
        Vec3i spawn = world.getSpawnPoint();
        Set<Integer> unload = (Set<Integer>) Access.world_chunks_to_unload(cache);
        for (Object o : new ArrayList<Object>((List<?>) Access.world_loaded_chunks(cache))) {
            WorldChunk chunk = (WorldChunk) o;
            int key = ChunkPos.toInt(chunk.chunkX, chunk.chunkZ);
            if (!wanted(chunk, keep, home, spawn) && plain(chunk) && !ticking.contains(key)) {
                unload.add(key);
            }
        }
    }

    static boolean wanted(WorldChunk chunk, List<int[]> keep, boolean home, Vec3i spawn) {
        for (int[] k : keep) {
            if (Math.abs(chunk.chunkX - k[0]) <= k[2] && Math.abs(chunk.chunkZ - k[1]) <= k[2]) {
                return true;
            }
        }
        int dx = chunk.chunkX * 16 + 8 - spawn.x;
        int dz = chunk.chunkZ * 16 + 8 - spawn.z;
        return home && dx >= -SPAWN && dx <= SPAWN && dz >= -SPAWN && dz <= SPAWN;
    }

    /** Terrain only: no block entity and no entity of any kind. */
    static boolean plain(WorldChunk chunk) {
        if (!chunk.blockEntities.isEmpty()) {
            return false;
        }
        for (List<?> section : chunk.entities) {
            if (!section.isEmpty()) {
                return false;
            }
        }
        return true;
    }

    /** The chunks that hold a pending scheduled tick (a tick the world would drop with the chunk). */
    private static Set<Integer> ticking(World world) {
        Set<Integer> out = new HashSet<>();
        for (Object o : (java.util.Collection<?>) Access.world_scheduled_ticks(world)) {
            ScheduledTick t = (ScheduledTick) o;
            out.add(ChunkPos.toInt(t.x >> 4, t.z >> 4));
        }
        return out;
    }

    /** Drops removed block entities whose chunk is gone, before the world's own cleanup reloads it. */
    private static void sweep(World world) {
        if (!(world.getChunkSource() instanceof ChunkCache)) {
            return;
        }
        for (Iterator<?> it = world.blockEntities.iterator(); it.hasNext();) {
            BlockEntity be = (BlockEntity) it.next();
            if (be.isRemoved() && !world.getChunkSource().hasChunk(be.x >> 4, be.z >> 4)) {
                it.remove();
            }
        }
    }
}
