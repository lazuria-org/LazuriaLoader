package lazuli.loader.adapter.host.game;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.SignBlockEntity;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.SignUpdatePacket;
import net.minecraft.world.World;

/**
 * The official server's description packets of block entities (rule {@code block-entities.description}):
 * after a tick's block changes in a chunk, and after a chunk's data, it sends each block entity's own
 * packet there. Only a sign has one in Beta: its four lines. The host's save-data sync carries every
 * other block entity on its side channel. A sign line longer than the packet's 15 characters (a mod's
 * generated sign) goes out cut to 15: the client refuses a longer one and leaves.
 */
final class Descriptions {
    /** The longest sign line the protocol's sign packet carries. */
    private static final int LINE = 15;

    private Descriptions() {
    }

    /** The block entity's description packet, or {@code null} for one that has none. */
    static Packet of(BlockEntity be) {
        if (be instanceof SignBlockEntity) {
            String[] lines = ((SignBlockEntity) be).lines.clone();
            for (int i = 0; i < lines.length; i++) {
                lines[i] = lines[i] != null && lines[i].length() > LINE ? lines[i].substring(0, LINE) : lines[i];
            }
            return new SignUpdatePacket(be.x, be.y, be.z, lines);
        }
        return null;
    }

    /**
     * The descriptions that follow a tick's changes in chunk ({@code cx}, {@code cz}), as the official player
     * manager sends them: the changed cell's block entity for a single change, none for a list, and every
     * block entity in the box the chunk data covers for ten changes or more.
     */
    static List<Packet> afterChanges(World world, int cx, int cz, ChangedBlocks changed) {
        List<Packet> out = new ArrayList<>();
        if (changed.count == 1) {
            add(out, world.getBlockEntity(cx * 16 + changed.box[0], changed.box[1], cz * 16 + changed.box[2]));
            return out;
        }
        if (changed.count < ChangedBlocks.LIST) {
            return out;
        }
        int[] box = changed.box;
        int minY = box[1] / 2 * 2;
        int maxY = minY + (box[4] / 2 + 1) * 2 - minY + 2;
        for (Object o : lazuli.loader.adapter.host.ListSnapshot.taken(world.blockEntities)) {
            BlockEntity be = (BlockEntity) o;
            int x = be.x - cx * 16, z = be.z - cz * 16;
            if (x >= box[0] && x <= box[3] && z >= box[2] && z <= box[5] && be.y >= minY && be.y < maxY) {
                add(out, be);
            }
        }
        return out;
    }

    private static void add(List<Packet> out, BlockEntity be) {
        Packet packet = be == null ? null : of(be);
        if (packet != null) {
            out.add(packet);
        }
    }
}
