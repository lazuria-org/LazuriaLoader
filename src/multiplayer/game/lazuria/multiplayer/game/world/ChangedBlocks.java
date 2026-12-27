package lazuria.multiplayer.game.world;

import net.minecraft.network.packet.BlockUpdatePacket;
import net.minecraft.network.packet.BlocksUpdatePacket;
import net.minecraft.network.packet.Packet;
import net.minecraft.world.World;

/**
 * One chunk's block changes in a tick, as the official server's player manager keeps them (rule
 * {@code blocks.changes}): its first ten distinct blocks, and the box of every change. They go out
 * as one block, a list under ten, else the box as chunk data with its height rounded out to even rows.
 */
public final class ChangedBlocks {
    static final int LIST = 10;
    final short[] list = new short[LIST];
    int count;
    final int[] box = new int[6];

    void add(int x, int y, int z) {
        int[] p = {x, y, z};
        for (int i = 0; i < 3; i++) {
            box[i] = count == 0 ? p[i] : Math.min(box[i], p[i]);
            box[i + 3] = count == 0 ? p[i] : Math.max(box[i + 3], p[i]);
        }
        if (count < LIST) {
            short s = (short) (x << 12 | z << 8 | y);
            for (int i = 0; i < count; i++) {
                if (list[i] == s) {
                    return;
                }
            }
            list[count++] = s;
        }
    }

    /** The packet of these changes in chunk ({@code cx}, {@code cz}): one block, a list, or the box as chunk data. */
    Packet packet(World world, int cx, int cz) {
        if (count == 1) {
            return ChangedBlocks.block(world, cx * 16 + box[0], box[1], cz * 16 + box[2]);
        }
        if (count < LIST) {
            BlocksUpdatePacket packet = new BlocksUpdatePacket();
            packet.chunkX = cx;
            packet.chunkZ = cz;
            packet.blockChangeCount = count;
            packet.positions = java.util.Arrays.copyOf(list, count);
            packet.blockIds = new byte[count];
            packet.blockMetadata = new byte[count];
            for (int i = 0; i < count; i++) {
                short s = list[i];
                int x = cx * 16 + (s >> 12 & 15);
                int z = cz * 16 + (s >> 8 & 15);
                packet.blockIds[i] = (byte) world.getBlock(x, s & 255, z);
                packet.blockMetadata[i] = (byte) world.getBlockMetadata(x, s & 255, z);
            }
            return packet;
        }
        int minY = box[1] / 2 * 2;
        int maxY = (box[4] / 2 + 1) * 2;
        return ChunkData.region(world, cx * 16 + box[0], minY, cz * 16 + box[2], box[3] - box[0] + 1,
                maxY - minY + 2, box[5] - box[2] + 1);
    }

    /** One cell's block and metadata, as the official server sends a single change. */
    public static BlockUpdatePacket block(World world, int x, int y, int z) {
        BlockUpdatePacket packet = new BlockUpdatePacket();
        packet.x = x;
        packet.y = y;
        packet.z = z;
        packet.block = world.getBlock(x, y, z);
        packet.metadata = world.getBlockMetadata(x, y, z);
        return packet;
    }
}
