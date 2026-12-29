package lazuria.multiplayer.game.console;

import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import lazuria.multiplayer.game.server.Host;
import lazuria.multiplayer.game.server.HostSettings;
import lazuria.multiplayer.rules.RconLogin;

/**
 * The remote console, opt-in ({@code [rcon] enabled = true} in {@code lazuria.toml}; Beta has none).
 * It speaks the RCON protocol later servers use: little-endian frames of length, request id, type
 * and a text; type 3 logs in with {@code rcon.password}, type 2 runs a console command. A command
 * runs on the game thread, in the host's tick, and its reply is every line it logged or answered.
 * It listens on {@code server-ip} at {@code rcon.port} and refuses to start without a password.
 */
final class Rcon {
    private static final int LOGIN = 3;
    private static final int COMMAND = 2;
    private static final int RESPONSE = 0;
    private static final int MAX_REQUEST = 1460;

    /** A command waiting for the game thread. */
    static final class Request {
        final String line;
        final StringBuilder reply = new StringBuilder();
        final CountDownLatch done = new CountDownLatch(1);

        Request(String line) {
            this.line = line;
        }
    }

    private final Host host;
    private final ServerSocket server;
    private final RconLogin login = new RconLogin();
    final ConcurrentLinkedQueue<Request> requests = new ConcurrentLinkedQueue<>();

    private Rcon(Host host, ServerSocket server) {
        this.host = host;
        this.server = server;
    }

    /** Starts listening when RCON is on and has a password; {@code null} otherwise. */
    static Rcon start(Host host) {
        HostSettings s = host.settings;
        if (!s.rcon || !s.dedicated()) {
            return null;
        }
        if (s.rconPassword.isEmpty()) {
            host.log("No rcon.password set in lazuria.toml; RCON stays off");
            return null;
        }
        try {
            ServerSocket socket = new ServerSocket(s.rconPort, 4, InetAddress.getByName(s.bind));
            Rcon rcon = new Rcon(host, socket);
            daemon(rcon::accept, "Host RCON");
            host.log("RCON running on " + s.bind + ":" + s.rconPort);
            return rcon;
        } catch (IOException error) {
            host.log("RCON cannot listen on " + s.bind + ":" + s.rconPort + ": " + error);
            return null;
        }
    }

    private static void daemon(Runnable body, String name) {
        Thread thread = new Thread(body, name);
        thread.setDaemon(true);
        thread.start();
    }

    private void accept() {
        while (!server.isClosed()) {
            try {
                Socket client = server.accept();
                client.setSoTimeout(RconLogin.LOGIN_MILLIS);
                if (!login.enters()) {
                    client.close();
                    continue;
                }
                daemon(() -> {
                    try {
                        serve(client);
                    } finally {
                        login.leaves();
                    }
                }, "Host RCON client");
            } catch (IOException error) {
                return;
            }
        }
    }

    private void serve(Socket client) {
        String who = client.getInetAddress().getHostAddress();
        boolean authenticated = false;
        try (Socket socket = client; DataInputStream in = new DataInputStream(socket.getInputStream())) {
            OutputStream out = socket.getOutputStream();
            while (true) {
                int length = Integer.reverseBytes(in.readInt());
                if (length < 10 || length > MAX_REQUEST) {
                    return;
                }
                byte[] body = new byte[length];
                in.readFully(body);
                ByteBuffer frame = ByteBuffer.wrap(body).order(ByteOrder.LITTLE_ENDIAN);
                int id = frame.getInt();
                int type = frame.getInt();
                String text = new String(body, 8, length - 10, StandardCharsets.UTF_8);
                if (type == LOGIN) {
                    authenticated = RconLogin.admitted(text, host.settings.rconPassword);
                    if (!authenticated) {
                        Thread.sleep(RconLogin.WRONG_MILLIS);
                    }
                    socket.setSoTimeout(120_000);
                    send(out, authenticated ? id : -1, COMMAND, "");
                    host.log("RCON login from " + who + (authenticated ? "" : " refused"));
                    if (!authenticated) {
                        return;
                    }
                } else if (type == COMMAND && authenticated) {
                    send(out, id, RESPONSE, run(text));
                } else if (type == COMMAND) {
                    send(out, -1, COMMAND, "");
                } else {
                    send(out, id, RESPONSE, "Unknown request " + Integer.toHexString(type));
                }
            }
        } catch (EOFException closed) {
            return;
        } catch (IOException | InterruptedException error) {
            host.log("RCON client " + who + ": " + error);
        }
    }

    private String run(String line) throws InterruptedException {
        Request request = new Request(line);
        requests.add(request);
        if (!request.done.await(30, TimeUnit.SECONDS)) {
            return "The host did not answer in 30 s";
        }
        synchronized (request.reply) {
            return request.reply.toString();
        }
    }

    /** One frame per 4,096 bytes of reply, as later servers split long answers. */
    private static void send(OutputStream out, int id, int type, String text) throws IOException {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        int at = 0;
        do {
            int n = Math.min(4096, bytes.length - at);
            ByteBuffer frame = ByteBuffer.allocate(14 + n).order(ByteOrder.LITTLE_ENDIAN);
            frame.putInt(10 + n).putInt(id).putInt(type).put(bytes, at, n).put((byte) 0).put((byte) 0);
            out.write(frame.array());
            at += n;
        } while (at < bytes.length);
        out.flush();
    }

    void close() {
        try {
            server.close();
        } catch (IOException ignored) {
            // closing anyway
        }
    }
}
