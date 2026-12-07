package lazuli.loader.adapter.host.game;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.packet.BlockEventPacket;
import net.minecraft.network.packet.BlockUpdatePacket;
import net.minecraft.network.packet.BlocksUpdatePacket;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.WorldEventPacket;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldEventListener;

/**
 * The host world's listener, as an original server's world listener: block changes collected per
 * chunk and sent once per tick (one block, a list under ten, else the changed box as chunk data),
 * entities handed to the tracker, world events to guests nearby. Block entities go to guests as
 * their own save data whenever it changed: on the game's notice, from a scan every 10 ticks, and
 * every tick for a block whose menu a guest has open.
 */
final class WorldChanges implements WorldEventListener {
    private final Host host;
    private final World world;
    private final EntityViews entities;
    private final Map<Long, Set<Short>> blocks = new LinkedHashMap<>();
    private final Set<BlockEntity> touched = new LinkedHashSet<>();
    private final Map<Long, byte[]> sent = new HashMap<>();
    /** Single blocks with a block entity the world's code asked to redraw this tick. */
    private final Set<Long> redraws = new LinkedHashSet<>();

    WorldChanges(Host host, World world, EntityViews entities) {
        this.host = host;
        this.world = world;
        this.entities = entities;
    }

    @Override
    public void notifyBlockChanged(int x, int y, int z) {
        if (y >= 0 && y < 128) {
            blocks.computeIfAbsent(ChunkView.key(x >> 4, z >> 4), k -> new LinkedHashSet<>())
                    .add((short) ((x & 15) << 12 | (z & 15) << 8 | y));
        }
    }

    /**
     * A redraw request for a block or two. Single-player mods ask for one after changing a block's
     * metadata quietly (no notice: a crank's stage) or a block entity's state (a machine lit while
     * running), where the original server's code would have notified the change. So the block goes to
     * guests as a change, and a block with a block entity is redrawn there after its new state. Larger
     * regions are light and column updates, which guests compute themselves.
     */
    @Override
    public void notifyRegionChanged(int x0, int y0, int z0, int x1, int y1, int z1) {
        if (x1 - x0 > 1 || y1 - y0 > 1 || z1 - z0 > 1 || y0 < 0 || y1 >= 128) {
            return;
        }
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                if (!world.getChunkSource().hasChunk(x >> 4, z >> 4)) {
                    continue;
                }
                for (int y = y0; y <= y1; y++) {
                    notifyBlockChanged(x, y, z);
                    Object be = world.getChunkAt(x >> 4, z >> 4).blockEntities.get(new BlockPos(x & 15, y, z & 15));
                    if (be instanceof BlockEntity && !((BlockEntity) be).isRemoved()) {
                        touched.add((BlockEntity) be);
                        redraws.add(position((BlockEntity) be));
                    }
                }
            }
        }
    }

    /** Sounds reach guests through {@link #sound}, where the host knows which ones to pass on. */
    @Override
    public void playSound(String sound, double x, double y, double z, float volume, float pitch) {
    }

    @Override
    public void addParticle(String type, double x, double y, double z, double vx, double vy, double vz) {
    }

    @Override
    public void notifyEntityAdded(Entity entity) {
        entities.add(entity);
    }

    @Override
    public void notifyEntityRemoved(Entity entity) {
        entities.remove(entity);
    }

    @Override
    public void notifyAmbientDarknessChanged() {
    }

    @Override
    public void playRecordMusic(String record, int x, int y, int z) {
    }

    @Override
    public void notifyBlockEntityChanged(int x, int y, int z, BlockEntity blockEntity) {
        if (blockEntity != null) {
            touched.add(blockEntity);
        }
    }

    /** A world event (sounds and particles of doors, records, breaking): guests within 64 blocks but its player. */
    @Override
    public void doEvent(PlayerEntity player, int event, int x, int y, int z, int data) {
        WorldEventPacket packet = new WorldEventPacket();
        packet.event = event;
        packet.x = x;
        packet.y = y;
        packet.z = z;
        packet.data = data;
        for (Guest g : host.playingIn(world)) {
            double dx = g.player.x - x;
            double dy = g.player.y - y;
            double dz = g.player.z - z;
            if (g.player != player && dx * dx + dy * dy + dz * dz < 64 * 64) {
                g.send(packet);
            }
        }
    }

    void blockEvent(int x, int y, int z, int type, int data) {
        BlockEventPacket packet = new BlockEventPacket();
        packet.x = x;
        packet.y = y;
        packet.z = z;
        packet.type = type;
        packet.data = data;
        for (Guest g : host.playingIn(world)) {
            if (g.view.hasBlock(x, z)) {
                g.send(packet);
            }
        }
    }

    /** Once per tick, after the world ticked. */
    /** A block entity whose save data is compared at this tick's flush. */
    void touch(BlockEntity be) {
        touched.add(be);
    }

    void flush() {
        for (Map.Entry<Long, Set<Short>> e : blocks.entrySet()) {
            int cx = (int) (e.getKey() >> 32);
            int cz = (int) (long) e.getKey();
            Short[] changed = e.getValue().toArray(new Short[0]);
            for (Guest g : host.playingIn(world)) {
                if (g.view.has(e.getKey())) {
                    g.sendBlocks(packet(world, cx, cz, changed));
                }
            }
            for (Short s : changed) {
                BlockEntity be = world.getBlockEntity(cx * 16 + (s >> 12 & 15), s & 255, cz * 16 + (s >> 8 & 15));
                if (be != null) {
                    touched.add(be);
                }
            }
        }
        blocks.clear();
        if (host.ticks % 10 == 0) {
            for (Object be : world.blockEntities) {
                touched.add((BlockEntity) be);
            }
        }
        // a menu open on a block: its block entity every tick, so a mod screen's progress moves as in single player
        for (Guest g : host.playingIn(world)) {
            int[] at = g.menuBlock;
            BlockEntity open = at == null ? null : world.getBlockEntity(at[1], at[2], at[3]);
            if (open != null) {
                touched.add(open);
            }
        }
        for (BlockEntity be : new ArrayList<>(touched)) {
            syncIfChanged(be);
        }
        touched.clear();
        for (long at : redraws) {
            int x = (int) (at >> 38), y = (int) (at << 52 >> 52), z = (int) (at << 26 >> 38);
            Packet packet = SyncPacket.redraw(x, y, z);
            packet.shouldDelay = true; // behind the block entity's new state
            for (Guest g : host.playingIn(world)) {
                if (g.view.hasBlock(x, z)) {
                    g.send(packet);
                }
            }
        }
        redraws.clear();
    }

    private static Packet packet(World world, int cx, int cz, Short[] changed) {
        if (changed.length == 1) {
            return block(world, cx * 16 + (changed[0] >> 12 & 15), changed[0] & 255, cz * 16 + (changed[0] >> 8 & 15));
        }
        if (changed.length < 10) {
            BlocksUpdatePacket packet = new BlocksUpdatePacket();
            packet.chunkX = cx;
            packet.chunkZ = cz;
            packet.blockChangeCount = changed.length;
            packet.positions = new short[changed.length];
            packet.blockIds = new byte[changed.length];
            packet.blockMetadata = new byte[changed.length];
            for (int i = 0; i < changed.length; i++) {
                short s = changed[i];
                int x = cx * 16 + (s >> 12 & 15);
                int z = cz * 16 + (s >> 8 & 15);
                packet.positions[i] = s;
                packet.blockIds[i] = (byte) world.getBlock(x, s & 255, z);
                packet.blockMetadata[i] = (byte) world.getBlockMetadata(x, s & 255, z);
            }
            return packet;
        }
        int[] box = {16, 128, 16, -1, -1, -1};
        for (Short s : changed) {
            int[] p = {s >> 12 & 15, s & 255, s >> 8 & 15};
            for (int i = 0; i < 3; i++) {
                box[i] = Math.min(box[i], p[i]);
                box[i + 3] = Math.max(box[i + 3], p[i]);
            }
        }
        return ChunkData.region(world, cx * 16 + box[0], box[1], cz * 16 + box[2], box[3] - box[0] + 1,
                box[4] - box[1] + 1, box[5] - box[2] + 1);
    }

    static BlockUpdatePacket block(World world, int x, int y, int z) {
        BlockUpdatePacket packet = new BlockUpdatePacket();
        packet.x = x;
        packet.y = y;
        packet.z = z;
        packet.block = world.getBlock(x, y, z);
        packet.metadata = world.getBlockMetadata(x, y, z);
        return packet;
    }

    private void syncIfChanged(BlockEntity be) {
        long key = position(be);
        if (be.isRemoved()) {
            sent.remove(key);
            return;
        }
        byte[] nbt = nbt(be);
        if (nbt == null || Arrays.equals(nbt, sent.get(key))) {
            return; // a save that throws: guests keep what they had, as without this sync
        }
        sent.put(key, nbt);
        Packet packet = SyncPacket.blockEntity(be.x, be.y, be.z, nbt);
        // behind chunk data and block changes, so the block it belongs to is there first
        packet.shouldDelay = true;
        for (Guest g : host.playingIn(world)) {
            if (g.view.hasBlock(be.x, be.z)) {
                g.send(packet);
            }
        }
    }

    /** A block entity a guest just received the chunk of: in the chunk data's (delayed) send queue. */
    void sendBlockEntity(Guest guest, BlockEntity be) {
        byte[] nbt = nbt(be);
        if (nbt == null) {
            return;
        }
        sent.putIfAbsent(position(be), nbt);
        Packet packet = SyncPacket.blockEntity(be.x, be.y, be.z, nbt);
        packet.shouldDelay = true;
        guest.send(packet);
    }

    /**
     * The block entity's save data, or {@code null} when its save code throws (a BuildCraft engine saved
     * before its first tick): that block entity alone is left out of the sync, logged once.
     */
    private byte[] nbt(BlockEntity be) {
        String key = be.getClass().getName() + " at " + be.x + " " + be.y + " " + be.z;
        return host.faults.call(key, "the save code of " + key, host.ticks, () -> {
            NbtCompound tag = new NbtCompound();
            be.writeNbt(tag);
            return SyncPacket.nbt(tag);
        });
    }

    private static long position(BlockEntity be) {
        return ((long) be.x & 0x3FFFFFF) << 38 | ((long) be.z & 0x3FFFFFF) << 12 | be.y & 0xFFF;
    }
}
