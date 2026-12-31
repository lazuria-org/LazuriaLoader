package lazuria.tools.bukkit.probe;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.Socket;
import net.minecraft.network.packet.ChatMessagePacket;
import net.minecraft.network.packet.CloseInventoryMenuPacket;
import net.minecraft.network.packet.DisconnectPacket;
import net.minecraft.network.packet.HandshakePacket;
import net.minecraft.network.packet.InventoryMenuClickSlotPacket;
import net.minecraft.network.packet.LoginPacket;
import net.minecraft.network.packet.OpenInventoryMenuPacket;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.PlayerMovePacket;
import net.minecraft.network.packet.PlayerMovePacket__PositionAndAngles;
import net.minecraft.network.packet.PlayerUsePacket;
import net.minecraft.network.packet.WorldChunkPacket;

/** Two ordinary guest connections. Change ownership while one guest has an inventory open. */
public final class StockPair implements AutoCloseable {
    private final String name;
    private final Socket socket;
    private final DataInputStream in;
    private final DataOutputStream out;
    private int x, y, z, menu = -1;
    private boolean placed, chunk;

    private StockPair(String name, int port) throws IOException {
        this.name = name;
        socket = new Socket("127.0.0.1", port);
        socket.setSoTimeout(10000);
        in = new DataInputStream(new BufferedInputStream(socket.getInputStream()));
        out = new DataOutputStream(socket.getOutputStream());
    }

    private void send(Packet packet) throws IOException { Packet.serialize(packet, out); }

    private void login() throws IOException {
        send(new HandshakePacket(name));
        await(null);
    }

    private void join() throws IOException {
        login();
        String[] at = command("/arena", "ARENA ").split("ARENA ")[1].split(" ");
        x = Integer.parseInt(at[0]);
        y = Integer.parseInt(at[1]);
        z = Integer.parseInt(at[2]);
    }

    private String await(String expected) throws IOException {
        long limit = System.nanoTime() + 15000000000L;
        while (System.nanoTime() < limit) {
            Packet packet = Packet.deserialize(in, false);
            if (packet == null) throw new AssertionError("early EOF");
            if (packet instanceof HandshakePacket) send(new LoginPacket(name, 14));
            if (packet instanceof DisconnectPacket) throw new AssertionError(((DisconnectPacket) packet).reason);
            if (packet instanceof WorldChunkPacket) chunk = true;
            if (packet instanceof PlayerMovePacket) {
                PlayerMovePacket p = (PlayerMovePacket) packet;
                send(new PlayerMovePacket__PositionAndAngles(p.x, p.y, p.minY, p.z, p.yaw, p.pitch, false));
                placed = true;
            }
            if (packet instanceof OpenInventoryMenuPacket) {
                menu = ((OpenInventoryMenuPacket) packet).menuId;
                System.out.println(name + " opened " + menu);
            }
            if (packet instanceof CloseInventoryMenuPacket) {
                if (((CloseInventoryMenuPacket) packet).id != menu) throw new AssertionError("wrong menu closed");
                menu = -1;
                if ("WAIT_FOR_CLOSE".equals(expected)) return "";
            }
            if (packet instanceof ChatMessagePacket) {
                String text = ((ChatMessagePacket) packet).message;
                System.out.println(name + " " + text);
                if (expected != null && text.contains(expected)) return text;
            }
            if (expected == null && placed && chunk) return "";
        }
        throw new AssertionError(name + " awaiting " + expected);
    }

    private String command(String line, String expected) throws IOException {
        send(new ChatMessagePacket(line));
        return await(expected);
    }

    private void check(boolean open) throws IOException {
        String state = command("/checkchest", "CHEST ");
        if (open != state.endsWith(", open") || open != (menu >= 0)) {
            throw new AssertionError(name + " expected open=" + open + ", got " + state + ", menu=" + menu);
        }
    }

    private void use(boolean open) throws IOException {
        send(new PlayerUsePacket(x, y, z, 1, null));
        check(open);
    }

    private static void nativePlugins(StockPair owner, StockPair other, boolean resume) throws IOException {
        owner.command("/role", "role admin");
        other.command("/role", "role player");
        owner.command("/perm set Visitor admin", "Permission denied");
        other.command("/setwarp denied", "Permission denied");
        if (resume) {
            other.command("/kit starter", "Kit ready in");
            other.command("/checkbag", "BAG 16 1 1");
            other.command("/home mine", "Arrived at home mine");
            other.command("/warp center", "Arrived at warp center");
            other.command("/spawn", "Arrived at spawn");
            owner.command("/tpaccept", "No matching request");
            System.out.println("PASS restart, roles, travel, inventory and kit deadline");
            return;
        }
        other.command("/sethome mine", "Saved home mine");
        owner.command("/home mine", "Unknown home");
        owner.command("/setwarp center", "Saved warp center");
        owner.command("/setspawn", "Command spawn saved");
        other.command("/warp center", "Arrived at warp center");
        other.command("/getpos", "X " + (owner.x + 1) + " Y " + owner.y);
        other.command("/back", "Arrived at return point");
        other.command("/getpos", "X " + (other.x - 1) + " Y " + other.y);
        other.command("/tpa Owner", "Request sent");
        owner.command("/tpdeny Visitor", "Request declined");
        other.command("/tpa Owner", "Request sent");
        owner.command("/tpaccept Visitor", "Accepted Visitor");
        other.await("Arrived at Owner");
        other.command("/home mine", "Arrived at home mine");
        owner.command("/msg visitor hello", "To Visitor");
        other.await("From Owner");
        other.command("/r hi", "To Owner");
        owner.await("From Visitor");
        other.use(true);
        other.command("/kit starter", "No items delivered");
        other.command("/checkbag", "BAG 0 0 0");
        other.send(new CloseInventoryMenuPacket(other.menu));
        other.menu = -1;
        other.command("/kit starter", "Received kit starter");
        other.command("/kit starter", "Kit ready in");
        other.command("/checkbag", "BAG 16 1 1");
        owner.command("/claim", " = Owner");
        owner.command("/rg info", " | Owner");
        owner.command("/rg addmember Visitor", "disabled");
        other.use(false);
        owner.command("/unclaim", " = -");
        other.command("/tpa Owner", "Request sent");
        System.out.println("PASS live roles, protected chunk, travel, consent, messages and kit conservation");
    }

    public void close() throws IOException {
        try { send(new DisconnectPacket("done")); } finally { socket.close(); }
    }

    public static void main(String[] args) throws IOException {
        int port = Integer.parseInt(args[0]);
        if (args.length > 1 && args[1].equals("profile")) {
            try (StockPair player = new StockPair("GuestTest", port)) {
                player.login();
                player.command("/role", "role player");
                player.command("/perm set GuestTest admin", "Permission denied");
                player.command("/claim", " = GuestTest");
                player.command("/claims", "1/16");
                player.command("/unclaim", " = -");
                player.command("/spawn", "Arrived at spawn");
                player.command("/sethome", "Saved home home");
                player.command("/home", "Arrived at home home");
                player.command("/kit starter", "Received kit starter");
                player.command("/kit starter", "Kit ready in");
                System.out.println("PASS unmodified profile and three native plugins");
            }
            return;
        }
        try (StockPair owner = new StockPair("Owner", port); StockPair other = new StockPair("Visitor", port)) {
            owner.join();
            other.join();
            if (args.length > 1) {
                nativePlugins(owner, other, args[1].equals("resume"));
                return;
            }
            other.use(true);
            owner.command("/claim", " = Owner");
            other.send(new InventoryMenuClickSlotPacket(other.menu, 0, 0, false, null, (short) 1));
            other.check(false);
            other.use(false);
            other.command("/claim", "already claimed by Owner");
            other.command("/unclaim", "already claimed by Owner");
            owner.use(true);
            owner.send(new CloseInventoryMenuPacket(owner.menu));
            owner.command("/unclaim", " = -");
            other.use(true);
            owner.command("/claim", " = Owner");
            other.await("WAIT_FOR_CLOSE");
            other.check(false);
            owner.command("/unclaim", " = -");
            System.out.println("PASS two guests, open-menu revocation, no loss or takeover, owner and release");
        }
    }
}
