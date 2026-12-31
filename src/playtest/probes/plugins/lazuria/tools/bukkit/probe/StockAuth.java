package lazuria.tools.bukkit.probe;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.Socket;
import java.util.UUID;
import net.minecraft.network.packet.ChatMessagePacket;
import net.minecraft.network.packet.DisconnectPacket;
import net.minecraft.network.packet.HandshakePacket;
import net.minecraft.network.packet.LoginPacket;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.PlayerMovePacket;
import net.minecraft.network.packet.PlayerMovePacket__PositionAndAngles;
import net.minecraft.network.packet.WorldChunkPacket;

/** Disposable protocol 14 peers. Only terminal actions and assertions are printed. */
public final class StockAuth implements AutoCloseable {
    private final Socket socket;
    private final DataInputStream input;
    private final DataOutputStream output;
    private final String name;
    private int logins, chunks;
    private String prompt;

    private StockAuth(String name, int port, String waitingFor) throws Exception {
        this.name = name;
        socket = new Socket("127.0.0.1", port);
        socket.setSoTimeout(8000);
        input = new DataInputStream(new BufferedInputStream(socket.getInputStream()));
        output = new DataOutputStream(socket.getOutputStream());
        send(new HandshakePacket(name));
        prompt = until(waitingFor);
    }

    private void send(Packet packet) throws IOException { Packet.serialize(packet, output); }

    private String until(String goal) throws Exception {
        long deadline = System.nanoTime() + 12000000000L;
        while (System.nanoTime() < deadline) {
            Packet packet = Packet.deserialize(input, false);
            if (packet == null) throw new AssertionError("Early EOF waiting for " + goal);
            if (packet instanceof HandshakePacket) send(new LoginPacket(name, 14));
            if (packet instanceof DisconnectPacket) {
                if (((DisconnectPacket) packet).reason.contains(goal)) return goal;
                throw new AssertionError("Disconnected waiting for " + goal + " | " + ((DisconnectPacket) packet).reason);
            }
            if (packet instanceof LoginPacket) logins++;
            if (packet instanceof WorldChunkPacket) chunks++;
            if (packet instanceof PlayerMovePacket) {
                PlayerMovePacket p = (PlayerMovePacket) packet;
                send(new PlayerMovePacket__PositionAndAngles(p.x, p.y, p.minY, p.z, p.yaw, p.pitch, false));
            }
            if (packet instanceof ChatMessagePacket) {
                String line = ((ChatMessagePacket) packet).message;
                if (line.contains(goal)) return line;
                if (line.contains("Received kit") || line.contains("Claim ") || line.contains("role admin")
                        || line.contains("Permissions saved")) throw new AssertionError("Unexpected command execution");
            }
        }
        throw new AssertionError("Timeout waiting for " + goal);
    }

    private void command(String text, String goal) throws Exception {
        Thread.sleep(250);
        send(new ChatMessagePacket(text));
        until(goal);
    }

    private void authorize(String action) throws Exception {
        String code = prompt.substring(prompt.lastIndexOf(' ') + 1);
        if (!code.matches("[0-9]{8}")) throw new AssertionError("Missing connection code");
        System.out.println("CONSOLE auth " + action + " " + name + " " + code);
        until("/register");
    }

    public void close() throws IOException { socket.close(); }

    private static String register(String password) { return "/register " + password + " " + password; }
    private static String random() { return UUID.randomUUID().toString().substring(0, 22); }

    public static void main(String[] args) throws Exception {
        int port = Integer.parseInt(args[0]);
        String current = System.getenv("BETA_TEST_SECRET");
        if (current == null) current = random();
        if (args.length > 1 && args[1].equals("resume")) {
            try (StockAuth player = new StockAuth("guesttest", port, "/login")) {
                player.command("/login " + current, "Autenticacao concluida");
                player.command("/kit starter", "Kit ready in");
                player.command("/claims", "1/16");
                player.command("/home base", "Arrived at home");
                player.command("/role", "role player");
                System.out.println("PASS restart, spelling, claims, homes and kit deadline");
            }
            return;
        }
        String first = random();
        try (StockAuth player = new StockAuth("GuestTest", port, "/register")) {
            for (String cmd : new String[] {"/role", "/kit starter", "/perm set GuestTest admin", "/claim", "hello"}) {
                player.command(cmd, "/register");
            }
            if (player.logins != 1 || player.chunks != 1) throw new AssertionError("Expected only waiting room");
            player.command(register("short"), "12 a 40");
            player.command("/register " + first + " different", "coincidem");
            player.command(register(first), "Autenticacao concluida");
            if (player.logins != 2) throw new AssertionError("Missing world entry");
            player.command("/role", "role player");
            player.command("/spawn", "Arrived at spawn");
            player.command("/claim", "= GuestTest");
            player.command("/sethome base", "Saved home base");
            player.command("/kit starter", "Received kit");
            player.command("/changepassword " + first + " " + current, "Senha alterada");
            player.command("/login " + current, "/changepassword");
            try (StockAuth duplicate = new StockAuth("GUESTTEST", port, "/login")) {
                duplicate.command("/login " + first, "Senha incorreta");
                duplicate.command("/login " + current, "ja esta conectada");
            }
            player.command("/role", "role player");
            System.out.println("PASS room isolation, registration, password change and duplicate session");
        }
        if (args.length == 1) return;
        Thread.sleep(500);
        try (StockAuth owner = new StockAuth("Owner", port, "reservado")) {
            owner.command(register(first), "reservado");
            owner.authorize("approve");
            owner.command(register(first), "Autenticacao concluida");
            owner.command("/role", "role admin");
            System.out.println("CONSOLE auth lock Owner");
            owner.until("bloqueada");
        }
        try (StockAuth locked = new StockAuth("Owner", port, "bloqueada")) {
            if (locked.logins != 0) throw new AssertionError("Locked account admitted");
        }
        System.out.println("CONSOLE auth unlock Owner");
        Thread.sleep(500);
        try (StockAuth owner = new StockAuth("Owner", port, "/login")) {
            owner.authorize("reset");
            owner.command(register(current), "Autenticacao concluida");
            owner.command("/role", "role admin");
        }
        try (StockAuth op = new StockAuth("Operator", port, "reservado")) {
            op.command("/give Operator 1 1", "reservado");
        }
        System.out.println("CONSOLE perm set Later admin");
        Thread.sleep(450);
        try (StockAuth later = new StockAuth("Later", port, "reservado")) {
            later.command(register(first), "reservado");
        }
        System.out.println("PASS console approval, lock, unlock, recovery, operator and live role isolation");
    }
}
