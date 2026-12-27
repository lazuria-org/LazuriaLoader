package lazuria.multiplayer.game.world;

import java.io.DataInputStream;
import lazuria.core.Hooks;
import lazuria.multiplayer.game.guest.Guest;
import lazuria.multiplayer.game.wire.SyncPacket;
import net.minecraft.client.world.MultiplayerWorld;
import net.minecraft.network.packet.BlockUpdatePacket;
import net.minecraft.network.packet.BlocksUpdatePacket;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.WorldChunkPacket;
import net.minecraft.world.World;

/**
 * StationAPI's block states on the side channel: behind each chunk, block or blocks packet, in its queue, the states in
 * its region that are not their block's default (rule {@code blocks.states}). The stationapi adapter reads and writes
 * them; without it nothing is sent.
 */
public final class BlockStates {
    private static final String COLLECT = "hosting.states";
    private static final String APPLY = "hosting.states-received";

    private BlockStates() {
    }

    /** The states that follow a block packet, or null when it has none. */
    public static Packet of(World world, Packet packet) {
        int[] places = places(packet);
        if (places == null || places.length == 0) {
            return null;
        }
        byte[] states = (byte[]) Hooks.fire(COLLECT, world, places, packet instanceof WorldChunkPacket).result();
        if (states == null) {
            return null;
        }
        Packet out = SyncPacket.of(SyncPacket.STATES, to -> to.write(states));
        out.shouldDelay = packet.shouldDelay;
        return out;
    }

    /** A chunk packet's box, ends exclusive; the places of a block or blocks packet, three numbers each; else null. */
    private static int[] places(Packet packet) {
        if (packet instanceof WorldChunkPacket) {
            WorldChunkPacket p = (WorldChunkPacket) packet;
            return new int[] {p.x, p.y, p.z, p.x + p.sizeX, p.y + p.sizeY, p.z + p.sizeZ};
        }
        if (packet instanceof BlockUpdatePacket) {
            BlockUpdatePacket p = (BlockUpdatePacket) packet;
            return new int[] {p.x, p.y, p.z};
        }
        if (!(packet instanceof BlocksUpdatePacket)) {
            return null;
        }
        BlocksUpdatePacket p = (BlocksUpdatePacket) packet;
        int[] out = new int[p.blockChangeCount * 3];
        for (int i = 0; i < p.blockChangeCount; i++) {
            out[i * 3] = p.chunkX * 16 + (p.positions[i] >> 12 & 15);
            out[i * 3 + 1] = p.positions[i] & 255;
            out[i * 3 + 2] = p.chunkZ * 16 + (p.positions[i] >> 8 & 15);
        }
        return out;
    }

    /** Guest: writes the host's states and redraws where one changed. */
    public static void received(MultiplayerWorld world, DataInputStream in) {
        int[] box = (int[]) Hooks.fire(APPLY, world, in).result();
        if (box != null) {
            world.notifyRegionChanged(box[0], box[1], box[2], box[3], box[4], box[5]);
        }
    }
}
