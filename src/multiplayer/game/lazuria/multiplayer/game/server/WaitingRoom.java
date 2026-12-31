package lazuria.multiplayer.game.server;

import java.util.Arrays;
import lazuria.hooks.b173.Access;
import lazuria.multiplayer.game.guest.Guest;
import net.minecraft.network.packet.ChatMessagePacket;
import lazuria.multiplayer.game.world.ChunkView;
import net.minecraft.network.packet.LoginPacket;
import net.minecraft.network.packet.PlayerMovePacket__PositionAndAngles;
import net.minecraft.network.packet.WorldChunkPacket;

/** A synthetic platform. No world, entity, saved data or real coordinates are needed to open Beta chat. */
final class WaitingRoom {
    private static final byte[] LANDING = landing();
    private WaitingRoom() { }

    private static byte[] landing() {
        byte[] raw = new byte[16 * 16 * 128 * 5 / 2];
        for (int column = 0; column < 256; column++) raw[column * 128 + 63] = 7;
        Arrays.fill(raw, 16 * 16 * 128 * 2, raw.length, (byte) 255);
        java.util.zip.Deflater deflater = new java.util.zip.Deflater();
        try {
            deflater.setInput(raw);
            deflater.finish();
            byte[] compressed = new byte[raw.length];
            int length = deflater.deflate(compressed);
            if (!deflater.finished()) throw new IllegalStateException("Could not encode waiting room");
            return Arrays.copyOf(compressed, length);
        } finally {
            deflater.end();
        }
    }

    static void open(Guest guest, LoginPacket greeting) {
        guest.send(greeting);
        guest.send(ChunkView.load(0, 0, true));
        WorldChunkPacket floor = new WorldChunkPacket();
        floor.sizeX = floor.sizeZ = 16;
        floor.sizeY = 128;
        floor.data = LANDING.clone();
        Access.chunk_packet_compressed_size_set(floor, floor.data.length);
        floor.shouldDelay = false;
        guest.send(floor);
        center(guest);
        guest.sendTime(6000);
        say(guest, guest.host.settings.playerTls ? "Lazuria | TLS 1.3. Use uma senha exclusiva para este servidor."
                : "Lazuria | Sem criptografia. Use rede privada e uma senha exclusiva.");
    }

    static void center(Guest guest) {
        guest.send(new PlayerMovePacket__PositionAndAngles(8.5, 65.62, 64, 8.5, 0, 0, true));
    }

    static void say(Guest guest, String message) { guest.send(new ChatMessagePacket(message)); }
}
