package lazuli.loader.adapter.host.game;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lazuli.loader.adapter.host.ChunkPacing;
import lazuli.loader.hooks.b173.Access;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.network.packet.LoadWorldChunkPacket;
import net.minecraft.network.packet.Packet;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import net.minecraft.world.chunk.WorldChunk;

/**
 * The chunks one guest has, as the official server's player manager keeps them ({@link ChunkPacing}):
 * its square is announced at login in the official spiral, cells enter and leave it as the guest
 * moves, and each of its moves sends the next waiting chunk's data (rule {@code chunks.pacing}). A
 * chunk is loaded when it is announced, as there.
 */
final class ChunkView implements ChunkPacing.Link {
    private final Guest guest;
    private final ChunkPacing pacing;
    /** How many times each chunk's data went to this guest (the proof trace's {@code K} lines). */
    private final Map<Long, Integer> sends = new HashMap<>();

    ChunkView(Guest guest) {
        this.guest = guest;
        this.pacing = new ChunkPacing(guest.host.settings.viewDistance);
    }

    static long key(int chunkX, int chunkZ) {
        return ChunkPacing.key(chunkX, chunkZ);
    }

    /** The guest's client dropped its world (a dimension change): nothing of the old one is loaded there. */
    void reset(World from) {
        for (ChunkPacing.Step step : pacing.leave()) {
            ChunkResidency.release(from, ChunkPacing.x(step.key), ChunkPacing.z(step.key));
            // the official player manager still unloads each chunk of the old square (rule dimensions.portal-order)
            guest.send(load(ChunkPacing.x(step.key), ChunkPacing.z(step.key), false));
        }
    }

    boolean has(long key) {
        return pacing.has(key);
    }

    boolean hasBlock(int x, int z) {
        return pacing.has(key(x >> 4, z >> 4));
    }

    /** Whether the data of the chunk holding block column ({@code x}, {@code z}) has gone out. */
    boolean filled(int x, int z) {
        return pacing.filled(key(x >> 4, z >> 4));
    }

    /** The world the square is of: the guest's when it joined (its player may already be elsewhere on a trip). */
    private World of;

    /** Whether the square has this chunk of {@code world}. */
    boolean has(World world, long key) {
        return of == world && pacing.has(key);
    }

    /** The guest joins its world (a login, a respawn): its square is announced around it. */
    void join() {
        of = guest.player.world;
        send(pacing.join(guest.player.x, guest.player.z));
    }

    /** The guest leaves its square: every chunk of it is unloaded on its client. */
    void leave() {
        send(pacing.leave());
    }

    /** The guest moved: the cells that entered and left its square. */
    void moved() {
        if (!pacing.joined()) {
            join();
        } else {
            send(pacing.move(guest.player.x, guest.player.z));
        }
    }

    /** A move of the guest's: the next waiting chunk's data, up to {@code budget} of them. */
    void sendNext(int budget) {
        for (int i = 0; i < budget; i++) {
            Long k = pacing.next(this);
            if (k == null) {
                return;
            }
            send(ChunkPacing.x(k), ChunkPacing.z(k));
        }
    }

    private void send(List<ChunkPacing.Step> steps) {
        for (ChunkPacing.Step step : steps) {
            int x = ChunkPacing.x(step.key);
            int z = ChunkPacing.z(step.key);
            if (step.load) {
                ChunkResidency.hold(guest.player.world, x, z);
            } else {
                ChunkResidency.release(guest.player.world, x, z);
            }
            guest.send(load(x, z, step.load));
        }
    }

    /**
     * The official chunk-data packets waiting in the guest's delayed queue: the host's side channel
     * (block entity data, wide ids) waits there too but is no packet of the official server, so it does
     * not count against the chunks in flight (rule {@code chunks.pacing}).
     */
    @Override
    public int waiting() {
        int count = 0;
        // the connection's writer thread takes from this queue under the connection's lock (rule chunks.pacing)
        synchronized (Access.connection_lock(guest.connection)) {
            for (Object o : (List<?>) Access.connection_delayed_send_queue(guest.connection)) {
                if (((Packet) o).getId() != guest.host.settings.packet) {
                    count++;
                }
            }
        }
        return count;
    }

    /** The chunk's full data and its block entities, in the queue chunk data shares. */
    private void send(int chunkX, int chunkZ) {
        WorldChunk chunk = guest.player.world.getChunkAt(chunkX, chunkZ);
        guest.sendBlocks(ChunkData.full(guest.player.world, chunkX, chunkZ));
        Proof.chunkSent(guest.name, chunkX, chunkZ, sends.merge(key(chunkX, chunkZ), 1, Integer::sum));
        for (Object be : new ArrayList<Object>((java.util.Collection<?>) chunk.blockEntities.values())) {
            guest.realm().changes.sendBlockEntity(guest, (BlockEntity) be);
            if (guest.realm().fields != null) {
                guest.realm().fields.sendMoved(guest, (BlockEntity) be);
            }
        }
    }

    private static LoadWorldChunkPacket load(int chunkX, int chunkZ, boolean load) {
        LoadWorldChunkPacket packet = new LoadWorldChunkPacket();
        packet.chunkX = chunkX;
        packet.chunkZ = chunkZ;
        packet.load = load;
        return packet;
    }

    /**
     * Whether a block entity is the one its chunk holds at its place. A mod that swaps a machine's
     * block keeps its block entity by setting it again after the new block built an empty one; the
     * game never removes that empty one from the world's list (single player keeps it ticking too).
     * Only the placed one stands for its place: the other's save data and fields would show guests an
     * empty machine every other round.
     */
    static boolean placed(World world, BlockEntity be) {
        if (!world.getChunkSource().hasChunk(be.x >> 4, be.z >> 4)) {
            return false;
        }
        return world.getChunkAt(be.x >> 4, be.z >> 4).blockEntities.get(new BlockPos(be.x & 15, be.y, be.z & 15)) == be;
    }
}
