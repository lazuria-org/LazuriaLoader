package lazuli.loader.adapter.host.game;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import lazuli.loader.hooks.b173.Access;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Vec3i;
import net.minecraft.world.World;
import net.minecraft.world.chunk.ChunkCache;
import net.minecraft.world.chunk.WorldChunk;

/**
 * Chunks far from every player unload and save, as the official server drops the chunks no player
 * watches: single player's chunk cache never unloads, so a host's memory would grow with the area
 * guests explore. Once a second, every loaded chunk outside each player's view (the host's own
 * player keeps its render distance) and, in the home world, outside the spawn area (128 blocks, as
 * the official server keeps it) is queued in the cache's own unload set; the cache unloads up to
 * 100 a tick, saving each. Off by default ({@code host.unload_chunks = true} turns it on): single
 * player never unloads a chunk in a session, and some mods' block entities do not survive the
 * round trip (a block entity rebuilt on load can recurse until the stack overflows).
 */
final class ChunkUnloader {
    private static final int SPAWN = 128;
    private static final int RENDER = 17;

    private ChunkUnloader() {
    }

    static void tick(Host host) {
        if (!host.settings.unloadChunks || host.ticks % 20 != 0) {
            return;
        }
        for (Realms.Realm r : host.realms.all()) {
            queue(host, r.world, r.world == host.world);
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
        Vec3i spawn = world.getSpawnPoint();
        Set<Integer> unload = (Set<Integer>) Access.world_chunks_to_unload(cache);
        for (Object o : new ArrayList<Object>((List<?>) Access.world_loaded_chunks(cache))) {
            WorldChunk chunk = (WorldChunk) o;
            if (!wanted(chunk, keep, home, spawn)) {
                unload.add(ChunkPos.toInt(chunk.chunkX, chunk.chunkZ));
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
}
