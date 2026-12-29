package lazuria.multiplayer.game.world;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lazuria.multiplayer.game.entities.EntityViews;
import lazuria.multiplayer.game.guest.Guest;
import lazuria.multiplayer.game.modcode.SideSplit;
import lazuria.multiplayer.game.server.Host;
import lazuria.multiplayer.game.wire.Payloads;
import lazuria.multiplayer.game.wire.SyncPacket;
import lazuria.multiplayer.rules.WatchedPackets;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.packet.BlockEventPacket;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.WorldEventPacket;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldEventListener;

/**
 * The host world's listener, as an original server's world listener: block changes collected per
 * chunk as the original's player manager keeps them (the first ten distinct blocks, and the box of
 * every change) and sent once per tick (one block, a list under ten, else the box as chunk data, its
 * height rounded out to even rows; rule {@code blocks.changes}),
 * entities handed to the tracker, world events to guests nearby. Block entities go to guests as
 * their own save data whenever it changed: on the game's notice, from a scan that comes to each every 10
 * ticks, and every tick for a block whose menu a guest has open. One in a chunk no guest has is not looked at:
 * a guest gets all of it with the chunk.
 */
public final class WorldChanges implements WorldEventListener {
    /** The scan comes to each block entity once in so many ticks. */
    private static final int SCAN = 10;
    private final Host host;
    private final World world;
    private final EntityViews entities;
    private final Map<Long, ChangedBlocks> blocks = new LinkedHashMap<>();
    private final Set<BlockEntity> touched = new LinkedHashSet<>();
    /** Block entities whose save or description threw for the first time: tried again at the next flush. */
    private final Set<BlockEntity> again = new LinkedHashSet<>();
    private final SentEntities sent = new SentEntities();
    /** Single blocks with a block entity the world's code asked to redraw this tick. */
    private final Set<Long> redraws = new LinkedHashSet<>();

    public WorldChanges(Host host, World world, EntityViews entities) {
        this.host = host;
        this.world = world;
        this.entities = entities;
    }

    @Override
    public void notifyBlockChanged(int x, int y, int z) {
        long key = ChunkView.key(x >> 4, z >> 4);
        // a chunk loading for a guest's square goes out with its load's changes in its data, as the official
        // player manager's chunk watcher loads the chunk before it starts keeping changes (rule blocks.changes)
        if (y >= 0 && y < 128 && !ChunkResidency.loadingChunk(key) && watched(key)) {
            blocks.computeIfAbsent(key, k -> new ChangedBlocks()).add(x & 15, y, z & 15);
        }
    }

    /**
     * Whether a guest watches the chunk now: the official player manager keeps a chunk's changes only
     * while it has a watcher, so a change before anyone watched (a world the guest is just arriving in)
     * goes out in the chunk's data, not as a change (rule blocks.changes).
     */
    private boolean watched(long key) {
        return host.watches(world, key);
    }

    /**
     * A redraw request for a block or two. Single-player mods ask for one after changing a block's
     * metadata quietly (no notice: a crank's stage) or a block entity's state (a machine lit while
     * running), where the original server's code would have notified the change. So the block goes to
     * guests as a change, and a block with a block entity is redrawn there after its new state. Larger
     * regions are light and column updates, which guests compute themselves. A game block's redraw is
     * the official server's no-op (its own fluids ask for one after a quiet change every client
     * makes itself), so only a mod's block goes out.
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
                    net.minecraft.block.Block block = net.minecraft.block.Block.BY_ID[world.getBlock(x, y, z)];
                    if (block == null || block.getClass().getName().startsWith("net.minecraft.")) {
                        continue;
                    }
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
        if (player == null && event == 2001 && host.context != null) {
            // a guest's dig: single player's interaction names no player, the official server names the digger
            player = host.context;
        }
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

    /** A block event once it ran: the official server sends it after the block's own work (a piston's push). */
    public void blockEvent(int x, int y, int z, int type, int data) {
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

    /** A block entity whose save data is compared at this tick's flush. */
    void touch(BlockEntity be) {
        touched.add(be);
    }

    /** The chunk's last watcher let it go: its changes not yet sent go with it. */
    void drop(long key) {
        blocks.remove(key);
        sent.drop(key);
    }

    /** Once per tick, after the world ticked. */
    public void flush() {
        for (Map.Entry<Long, ChangedBlocks> e : blocks.entrySet()) {
            int cx = (int) (e.getKey() >> 32);
            int cz = (int) (long) e.getKey();
            ChangedBlocks changed = e.getValue();
            List<Packet> descriptions = Descriptions.afterChanges(world, cx, cz, changed);
            WatchedPackets.send(host.playingIn(world), g -> g.view.has(e.getKey()), SideSplit.moddedMachines(),
                    () -> changed.packet(world, cx, cz), (g, packet) -> {
                        g.sendBlocks(packet);
                        descriptions.forEach(g::sendBlocks);
                    });
            for (int i = 0; i < changed.count; i++) {
                short s = changed.list[i];
                BlockEntity be = world.getBlockEntity(cx * 16 + (s >> 12 & 15), s & 255, cz * 16 + (s >> 8 & 15));
                if (be != null) {
                    touched.add(be);
                }
            }
            gone(e.getKey());
        }
        blocks.clear();
        if (!host.playingIn(world).isEmpty()) {
            // a tenth of them each tick, by place: a large world's thousands at once held the tick up. A copy: a mod's
            // own thread can add a block entity as the list is read (rule host.count-snapshot)
            for (Object o : lazuria.multiplayer.rules.ListSnapshot.taken(world.blockEntities)) {
                BlockEntity be = (BlockEntity) o;
                if (Math.floorMod(be.x * 3 + be.y * 7 + be.z - host.ticks, SCAN) == 0) {
                    touched.add(be);
                }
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
        touched.addAll(again);
        again.clear();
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

    /**
     * A block entity guests were sent that its chunk no longer holds, once a block of the chunk changed: guests are
     * told with empty save data (rule {@code guest.block-entity-gone}).
     */
    private void gone(long chunk) {
        for (long at : new ArrayList<>(sent.places(chunk))) {
            int x = (int) (at >> 38), y = (int) (at << 52 >> 52), z = (int) (at << 26 >> 38);
            if (ChunkView.key(x >> 4, z >> 4) != chunk) {
                continue;
            }
            Object held = world.getChunkAt(x >> 4, z >> 4).blockEntities.get(new BlockPos(x & 15, y, z & 15));
            if (held instanceof BlockEntity && !((BlockEntity) held).isRemoved()) {
                continue;
            }
            sent.forget(at);
            Packet packet = SyncPacket.blockEntity(x, y, z, SyncPacket.nbt(new NbtCompound()));
            for (Guest g : host.playingIn(world)) {
                if (g.view.hasBlock(x, z)) {
                    g.send(packet);
                }
            }
        }
    }

    private void syncIfChanged(BlockEntity be) {
        long key = position(be);
        if (be.isRemoved()) {
            sent.forget(key);
            return;
        }
        if (!watched(ChunkView.key(be.x >> 4, be.z >> 4)) || !ChunkView.placed(world, be)) {
            return;
        }
        List<Packet> packets = packets(be, key, false);
        if (packets.isEmpty()) {
            return;
        }
        for (Guest g : host.playingIn(world)) {
            if (g.view.hasBlock(be.x, be.z)) {
                packets.forEach(g::send);
            }
        }
    }

    /** A block entity a guest just received the chunk of: in the chunk data's (delayed) send queue. */
    void sendBlockEntity(Guest guest, BlockEntity be) {
        Packet description = Descriptions.of(be);
        if (description != null) {
            guest.send(description);
        }
        packets(be, position(be), true).forEach(guest::send);
    }

    private List<Packet> packets(BlockEntity be, long key, boolean entire) {
        byte[] nbt = nbt(be);
        List<Packet> out = entire ? sent.entire(host, be, key, nbt)
                : nbt == null ? java.util.Collections.emptyList() : sent.changed(host, be, key, nbt);
        if (nbt == null ? host.faults.retriesNext(be, host.ticks)
                : Payloads.mods125() && host.descriptions.retriesNext(be, host.ticks)) {
            again.add(be);
        }
        return out;
    }

    /**
     * The block entity's save data, or {@code null} when its save code throws (a BuildCraft engine saved
     * before its first tick): that block entity alone is left out of the sync, logged once.
     */
    private byte[] nbt(BlockEntity be) {
        return host.faults.call(be, () -> "the save code of " + faultKey(be), host.ticks, () -> {
            NbtCompound tag = new NbtCompound();
            be.writeNbt(tag);
            return SyncPacket.nbt(tag);
        });
    }

    private static String faultKey(BlockEntity be) {
        return be.getClass().getName() + " at " + be.x + " " + be.y + " " + be.z;
    }

    private static long position(BlockEntity be) {
        return ((long) be.x & 0x3FFFFFF) << 38 | ((long) be.z & 0x3FFFFFF) << 12 | be.y & 0xFFF;
    }
}
