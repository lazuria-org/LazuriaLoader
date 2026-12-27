package lazuli.loader.adapter.host.game;

import java.io.ByteArrayOutputStream;
import java.util.zip.Deflater;
import lazuli.loader.hooks.b173.Access;
import net.minecraft.network.packet.WorldChunkPacket;
import net.minecraft.world.LightType;
import net.minecraft.world.World;
import net.minecraft.world.chunk.WorldChunk;

/**
 * Chunk data packets built from the host's world through the chunk's getters, so any storage a mod
 * gives chunks works: per column the low byte of each block id, then metadata, block light and sky
 * light as nibbles, deflated, in the order the original client unpacks.
 */
final class ChunkData {
    private ChunkData() {
    }

    static WorldChunkPacket full(World world, int chunkX, int chunkZ) {
        return region(world, chunkX * 16, 0, chunkZ * 16, 16, 128, 16);
    }

    /** A box inside one chunk; {@code y} and {@code sizeY} are made even. */
    static WorldChunkPacket region(World world, int x, int y, int z, int sizeX, int sizeY, int sizeZ) {
        int y0 = y & ~1;
        int y1 = Math.min(128, (y + sizeY + 1) & ~1);
        WorldChunk chunk = world.getChunkAt(x >> 4, z >> 4);
        int columns = sizeX * sizeZ;
        int height = y1 - y0;
        byte[] raw = new byte[columns * Math.max(height, sizeY) * 5 / 2]; // the official buffer is sized by the asked height
        int at = 0;
        for (int dx = 0; dx < sizeX; dx++) {
            for (int dz = 0; dz < sizeZ; dz++) {
                for (int dy = y0; dy < y1; dy++) {
                    raw[at++] = (byte) chunk.getBlockAt((x + dx) & 15, dy, (z + dz) & 15);
                }
            }
        }
        for (int layer = 0; layer < 3; layer++) {
            for (int dx = 0; dx < sizeX; dx++) {
                for (int dz = 0; dz < sizeZ; dz++) {
                    for (int dy = y0; dy < y1; dy += 2) {
                        int lx = (x + dx) & 15;
                        int lz = (z + dz) & 15;
                        raw[at++] = (byte) (nibble(chunk, layer, lx, dy, lz) | nibble(chunk, layer, lx, dy + 1, lz) << 4);
                    }
                }
            }
        }
        WorldChunkPacket packet = new WorldChunkPacket();
        packet.x = x;
        packet.y = y0;
        packet.z = z;
        packet.sizeX = sizeX;
        packet.sizeY = sizeY; // the official server writes the asked height and clamps only the data (World#getChunkData)
        packet.sizeZ = sizeZ;
        packet.data = deflate(raw);
        packet.shouldDelay = true;
        Access.chunk_packet_compressed_size_set(packet, packet.data.length);
        return packet;
    }

    private static int nibble(WorldChunk chunk, int layer, int x, int y, int z) {
        switch (layer) {
            case 0:
                return chunk.getBlockMetadataAt(x, y, z) & 15;
            case 1:
                return chunk.getLightAt(LightType.BLOCK, x, y, z) & 15;
            default:
                return chunk.getLightAt(LightType.SKY, x, y, z) & 15;
        }
    }

    private static byte[] deflate(byte[] raw) {
        Deflater deflater = new Deflater(Deflater.DEFAULT_COMPRESSION);
        try {
            deflater.setInput(raw);
            deflater.finish();
            ByteArrayOutputStream out = new ByteArrayOutputStream(raw.length / 4);
            byte[] buffer = new byte[8192];
            while (!deflater.finished()) {
                out.write(buffer, 0, deflater.deflate(buffer));
            }
            return out.toByteArray();
        } finally {
            deflater.end();
        }
    }
}
