package lazuria.mods.wideids;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import lazuria.hooks.b173.Access;
import lazuria.api.Mappings;

/** The block positions a chunk, block or blocks packet carries, and the full ids above 255 among them. */
final class WideRegions {
    private final String chunkPacket;
    private final String blockPacket;
    private final String blocksPacket;
    private final String chunkClass;

    WideRegions(Mappings mappings) {
        chunkClass = runtime(mappings, Access.chunk_get_ref[0]);
        chunkPacket = runtime(mappings, Access.chunk_packet_x_ref[0]);
        blockPacket = runtime(mappings, Access.block_packet_x_ref[0]);
        blocksPacket = runtime(mappings, Access.blocks_packet_chunk_x_ref[0]);
    }

    private static String runtime(Mappings mappings, String intermediary) {
        return mappings.mapClass("intermediary", intermediary).replace('/', '.');
    }

    /**
     * The entries {@code x y z id metadata} above 255 a chunk, block or blocks packet carries, read from
     * {@code world}, or {@code null} for any other packet. A chunk packet is a box; a block or blocks
     * packet is its positions (two positions are six numbers too, so the kind decides, not the length).
     */
    List<int[]> entries(Object world, Object packet) {
        int[] at = box(packet);
        if (at == null) {
            return null;
        }
        return packet.getClass().getName().equals(chunkPacket) ? collect(world, at) : points(world, at);
    }

    /**
     * A chunk packet's box {@code x0 y0 z0 x1 y1 z1} (end exclusive), the positions of a block or
     * blocks packet as {@code x y z} triples, or {@code null} for any other packet.
     */
    int[] box(Object packet) {
        String type = packet.getClass().getName();
        if (type.equals(chunkPacket)) {
            int x = (Integer) Access.chunk_packet_x(packet);
            int y = (Integer) Access.chunk_packet_y(packet);
            int z = (Integer) Access.chunk_packet_z(packet);
            return new int[] {x, y, z, x + (Integer) Access.chunk_packet_size_x(packet),
                y + (Integer) Access.chunk_packet_size_y(packet), z + (Integer) Access.chunk_packet_size_z(packet)};
        }
        if (type.equals(blockPacket)) {
            return new int[] {(Integer) Access.block_packet_x(packet), (Integer) Access.block_packet_y(packet),
                (Integer) Access.block_packet_z(packet)};
        }
        if (!type.equals(blocksPacket)) {
            return null;
        }
        int cx = (Integer) Access.blocks_packet_chunk_x(packet) * 16;
        int cz = (Integer) Access.blocks_packet_chunk_z(packet) * 16;
        short[] positions = (short[]) Access.blocks_packet_positions(packet);
        int count = (Integer) Access.blocks_packet_count(packet);
        int[] out = new int[count * 3];
        for (int i = 0; i < count; i++) {
            out[i * 3] = cx + (positions[i] >> 12 & 15);
            out[i * 3 + 1] = positions[i] & 255;
            out[i * 3 + 2] = cz + (positions[i] >> 8 & 15);
        }
        return out;
    }

    /** Entries {@code x y z id metadata} for the positions whose id is above 255. */
    List<int[]> points(Object world, int[] positions) {
        List<int[]> out = new ArrayList<>();
        for (int i = 0; i + 2 < positions.length; i += 3) {
            add(out, world, positions[i], positions[i + 1], positions[i + 2]);
        }
        return out;
    }

    /**
     * Entries for a box: from the loader's high bytes where it keeps them, else through the game's getter. A
     * chunk of a subclass that keeps its blocks itself (StationAPI's flattened chunk) never uses the high bytes.
     */
    List<int[]> collect(Object world, int[] box) {
        List<int[]> out = new ArrayList<>();
        for (int cx = box[0] >> 4; cx <= box[3] - 1 >> 4; cx++) {
            for (int cz = box[2] >> 4; cz <= box[5] - 1 >> 4; cz++) {
                Object chunk = Access.world_chunk(world, cx, cz);
                if (WideStorage.own && chunk instanceof WideChunk && chunk.getClass().getName().equals(chunkClass)) {
                    stored(out, (WideChunk) chunk, cx, cz, box);
                } else {
                    for (int x = Math.max(box[0], cx * 16); x < Math.min(box[3], cx * 16 + 16); x++) {
                        for (int z = Math.max(box[2], cz * 16); z < Math.min(box[5], cz * 16 + 16); z++) {
                            for (int y = Math.max(0, box[1]); y < Math.min(128, box[4]); y++) {
                                add(out, world, x, y, z);
                            }
                        }
                    }
                }
            }
        }
        return out;
    }

    private static void stored(List<int[]> out, WideChunk chunk, int cx, int cz, int[] box) {
        byte[] high = chunk.lazuria$wide();
        if (high == null) {
            return;
        }
        byte[] low = (byte[]) Access.chunk_blocks(chunk);
        Object nibbles = Access.chunk_metadata(chunk);
        Object[] blocks = (Object[]) Access.block_table(null);
        for (int i = 0; i < high.length; i++) {
            if (high[i] == 0) {
                continue;
            }
            int x = cx * 16 + (i >> 11 & 15);
            int z = cz * 16 + (i >> 7 & 15);
            int y = i & 127;
            if (x >= box[0] && x < box[3] && y >= box[1] && y < box[4] && z >= box[2] && z < box[5]) {
                int id = (high[i] & 0xff) << 8 | low[i] & 0xff;
                if (!WideStorage.known(blocks, id)) {
                    continue; // a stale high byte: the cell shows its low byte, which the packet carries
                }
                out.add(new int[] {x, y, z, id, (Integer) Access.nibble_get(nibbles, i >> 11 & 15, y, i >> 7 & 15)});
            }
        }
    }

    /**
     * Client, after a chunk packet wrote its box, where the game keeps wide ids itself (a jar-mod's
     * own high bytes, {@code WideStorage.own} false): the packet wrote low bytes only and left that
     * storage's high bytes as they were, so a cell that held a wide id shows a stale one (an id of no
     * block, which the game's renderers fail on, or another block). Each cell of the box above 255
     * gets what the packet's entries say: an entry's id where one waits for that cell (a cell that
     * already shows it is left alone, with its block entity), else the low byte the packet carried.
     * The cells that wait for an id are air until every other cell is right: a block's callback, as it is
     * set, asks its neighbours, and a low byte alone may have no block (an IC2 dynamite beside a wide
     * block stopped the game of a guest who came back to it).
     */
    void clearStale(Object handler, Object packet) {
        int[] box = WideStorage.own ? null : box(packet);
        Object world = box == null ? null : Access.client_world(handler);
        if (world == null) {
            return;
        }
        Map<Long, int[]> latest = WideWire.latest();
        List<int[]> waiting = new ArrayList<>();
        for (int cx = box[0] >> 4; cx <= box[3] - 1 >> 4; cx++) {
            for (int cz = box[2] >> 4; cz <= box[5] - 1 >> 4; cz++) {
                Object chunk = Access.world_chunk(world, cx, cz);
                for (int x = Math.max(box[0], cx * 16); x < Math.min(box[3], cx * 16 + 16); x++) {
                    for (int z = Math.max(box[2], cz * 16); z < Math.min(box[5], cz * 16 + 16); z++) {
                        for (int y = Math.max(0, box[1]); y < Math.min(128, box[4]); y++) {
                            if (settle(chunk, x, y, z, latest.get(pos(x, y, z)))) {
                                waiting.add(latest.get(pos(x, y, z)));
                            }
                        }
                    }
                }
            }
        }
        for (int[] entry : waiting) {
            Access.world_packet_block(world, entry[0], entry[1], entry[2], entry[3], entry[4]);
        }
    }

    /** Clears a cell of what the packet did not say; true when it is air now and waits for the entry's block. */
    private static boolean settle(Object chunk, int x, int y, int z, int[] entry) {
        int id = (Integer) Access.chunk_get(chunk, x & 15, y, z & 15);
        boolean named = entry != null && (entry[3] & 0xFF) == (id & 0xFF);
        if (named && id == entry[3]) {
            return false;
        }
        if (id > 255) {
            lowOnly(chunk, x, y, z, id);
        }
        if (named) {
            ((byte[]) Access.chunk_blocks(chunk))[WideStorage.index(x & 15, y, z & 15)] = 0;
        }
        return named;
    }

    /**
     * Leaves a cell its low byte and metadata, as the packet wrote them, by zeroing the jar-mod's high
     * byte raw: never through the game's setter, whose block callbacks would run inside the chunk packet.
     */
    private static void lowOnly(Object chunk, int x, int y, int z, int id) {
        int index = WideStorage.index(x & 15, y, z & 15);
        int high = ForeignHigh.clear(chunk, (byte[]) Access.chunk_blocks(chunk), index, id);
        if (high >= 0 && (Integer) Access.chunk_get(chunk, x & 15, y, z & 15) == (id & 0xFF)) {
            return;
        }
        ForeignHigh.restore(chunk, index, high);
        WideWire.stale(x, y, z, id);
    }

    /** A block position as one key. */
    static long pos(int x, int y, int z) {
        return ((long) x & 0x3FFFFFF) << 38 | ((long) z & 0x3FFFFFF) << 12 | y & 0xFFF;
    }

    private static void add(List<int[]> out, Object world, int x, int y, int z) {
        int id = (Integer) Access.world_block(world, x, y, z);
        if (id > 255) {
            out.add(new int[] {x, y, z, id, (Integer) Access.world_metadata(world, x, y, z)});
        }
    }
}
