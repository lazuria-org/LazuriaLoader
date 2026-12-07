package lazuli.loader.adapter.host.game;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.network.packet.LoadWorldChunkPacket;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.chunk.WorldChunk;

/** The chunks one guest has: a square of the view distance around it, sent nearest first. */
final class ChunkView {
    private final Guest guest;
    private final Set<Long> loaded = new HashSet<>();

    ChunkView(Guest guest) {
        this.guest = guest;
    }

    static long key(int chunkX, int chunkZ) {
        return (long) chunkX << 32 | chunkZ & 0xFFFFFFFFL;
    }

    /** The guest's client dropped its world (a dimension change): nothing of the old one is loaded there. */
    void reset() {
        loaded.clear();
    }

    boolean has(long key) {
        return loaded.contains(key);
    }

    boolean hasBlock(int x, int z) {
        return loaded.contains(key(x >> 4, z >> 4));
    }

    /** Unloads what left the square, then sends up to {@code budget} missing chunks, nearest first. */
    void tick(int budget) {
        int cx = MathHelper.floor(guest.player.x) >> 4;
        int cz = MathHelper.floor(guest.player.z) >> 4;
        int r = guest.host.settings.viewDistance;
        for (Iterator<Long> it = loaded.iterator(); it.hasNext();) {
            long k = it.next();
            int x = (int) (k >> 32);
            int z = (int) k;
            if (Math.abs(x - cx) > r || Math.abs(z - cz) > r) {
                it.remove();
                guest.send(load(x, z, false));
            }
        }
        int sent = 0;
        for (int ring = 0; ring <= r && sent < budget; ring++) {
            for (int[] c : ring(cx, cz, ring)) {
                if (sent < budget && !loaded.contains(key(c[0], c[1]))) {
                    send(c[0], c[1]);
                    sent++;
                }
            }
        }
    }

    private static List<int[]> ring(int cx, int cz, int ring) {
        List<int[]> out = new ArrayList<>();
        for (int x = cx - ring; x <= cx + ring; x++) {
            for (int z = cz - ring; z <= cz + ring; z++) {
                if (Math.max(Math.abs(x - cx), Math.abs(z - cz)) == ring) {
                    out.add(new int[] {x, z});
                }
            }
        }
        return out;
    }

    /** The chunk, its full data and its block entities. */
    void send(int chunkX, int chunkZ) {
        WorldChunk chunk = guest.player.world.getChunkAt(chunkX, chunkZ);
        guest.send(load(chunkX, chunkZ, true));
        guest.sendBlocks(ChunkData.full(guest.player.world, chunkX, chunkZ));
        loaded.add(key(chunkX, chunkZ));
        for (Object be : new ArrayList<Object>((java.util.Collection<?>) chunk.blockEntities.values())) {
            guest.realm().changes.sendBlockEntity(guest, (BlockEntity) be);
        }
    }

    private static LoadWorldChunkPacket load(int chunkX, int chunkZ, boolean load) {
        LoadWorldChunkPacket packet = new LoadWorldChunkPacket();
        packet.chunkX = chunkX;
        packet.chunkZ = chunkZ;
        packet.load = load;
        return packet;
    }
}
