package lazuria.tools.bukkit.probe;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.net.Socket;
import net.minecraft.network.packet.ChatMessagePacket;
import net.minecraft.network.packet.DisconnectPacket;
import net.minecraft.network.packet.HandshakePacket;
import net.minecraft.network.packet.LoginPacket;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.PlayerMovePacket;
import net.minecraft.network.packet.PlayerMovePacket__PositionAndAngles;
import net.minecraft.network.packet.WorldChunkPacket;

/** Use the stock client's own packet codec without loading any loader extensions. */
public final class StockGuest {
    private StockGuest() { }

    public static void main(String[] args) throws Exception {
        try (Socket socket = new Socket("127.0.0.1", Integer.parseInt(args[0]))) {
            socket.setSoTimeout(10000);
            DataInputStream in = new DataInputStream(new BufferedInputStream(socket.getInputStream()));
            DataOutputStream out = new DataOutputStream(socket.getOutputStream());
            String name = "GuestTest";
            Packet.serialize(new HandshakePacket(name), out);
            boolean self = args.length > 1 && args[1].equals("self");
            boolean chunk = false, placed = false, reply = false, claim = args.length == 1;
            long limit = System.nanoTime() + 30000000000L;
            while (System.nanoTime() < limit) {
                Packet packet = Packet.deserialize(in, false);
                if (packet == null) throw new AssertionError("early EOF");
                if (packet instanceof HandshakePacket) Packet.serialize(new LoginPacket(name, 14), out);
                if (packet instanceof DisconnectPacket) throw new AssertionError(((DisconnectPacket) packet).reason);
                if (packet instanceof WorldChunkPacket) chunk = true;
                if (packet instanceof PlayerMovePacket) {
                    PlayerMovePacket p = (PlayerMovePacket) packet;
                    Packet.serialize(new PlayerMovePacket__PositionAndAngles(p.x, p.y, p.minY, p.z, p.yaw, p.pitch, false), out);
                    if (!placed) Packet.serialize(new ChatMessagePacket(self ? "/claim" : "/betaprobe"), out);
                    if (!placed && !claim && !self) Packet.serialize(new ChatMessagePacket("/claimprobe"), out);
                    placed = true;
                }
                if (packet instanceof ChatMessagePacket) {
                    String text = ((ChatMessagePacket) packet).message;
                    System.out.println(text);
                    if (self) {
                        if (text.contains("Claim 0,") && text.endsWith(" = " + name)) {
                            reply = true;
                            Packet.serialize(new ChatMessagePacket("/unclaim"), out);
                        }
                        claim |= reply && text.contains("Claim 0,") && text.endsWith(" = -");
                    } else {
                        reply |= text.contains("Beta probe OK");
                        claim |= text.contains("Claim checks OK");
                    }
                }
                if (placed && reply && chunk && claim) {
                    Packet.serialize(new DisconnectPacket("done"), out);
                    socket.setSoTimeout(1200);
                    try {
                        while (in.read() != -1) { /* drain the final batch */ }
                    } catch (java.net.SocketTimeoutException done) {
                        // Some Beta hosts wait for the peer to close the socket.
                    }
                    System.out.println("PASS stock login, placement, chunk and " + (self ? "self-service" : "Bukkit reply"));
                    return;
                }
            }
            throw new AssertionError("stock login timeout");
        }
    }
}
