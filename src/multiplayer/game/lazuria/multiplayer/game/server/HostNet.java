package lazuria.multiplayer.game.server;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * The host's sockets: the listener, whose thread only accepts (the game thread handles every
 * connection), and the LAN announcement every 1.5 s, {@code [MOTD]text[/MOTD][AD]port[/AD]} to port
 * {@link #PORT} of the group {@link #GROUP}, of the LAN broadcast address and of this machine (a
 * network may drop one or the other). Beta has no LAN list; a client can always join by address.
 */
public final class HostNet {
    public static final String GROUP = "224.0.2.60";
    public static final int PORT = 4445;
    private final Host host;
    private final ServerSocket server;
    private final ConcurrentLinkedQueue<Socket> accepted = new ConcurrentLinkedQueue<>();
    private volatile boolean open = true;

    HostNet(Host host) throws IOException {
        this.host = host;
        server = lazuria.multiplayer.HeldSocket.server();
        server.setReuseAddress(true);
        server.bind(new InetSocketAddress(InetAddress.getByName(host.settings.bind), host.settings.port));
        Thread accept = new Thread(this::accept, "Host listener");
        accept.setDaemon(true);
        accept.start();
        host.log("Done: hosting " + host.settings.mode + " on " + host.settings.bind + ":" + server.getLocalPort());
        if (host.settings.dedicated()) {
            // the official server's console lines a server panel waits for (rule console.startup)
            host.log("Done (" + (System.nanoTime() - DedicatedHost.STARTED) + "ns)! For help, type \"help\" or \"?\"");
        }
        if (host.settings.broadcast) {
            Thread announce = new Thread(this::announce, "Host LAN announcement");
            announce.setDaemon(true);
            announce.start();
        }
    }

    int port() {
        return server.getLocalPort();
    }

    Socket accepted() {
        return accepted.poll();
    }

    private void accept() {
        while (open) {
            try {
                accepted.add(server.accept());
            } catch (IOException error) {
                if (open) {
                    host.log("no new guest can come in just now: " + error);
                    rest(); // it may fail for long (too many open files), as fast as it is asked
                }
            }
        }
    }

    private static void rest() {
        try {
            Thread.sleep(1000);
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
        }
    }

    private void announce() {
        byte[] message = lazuria.multiplayer.HostWire.announcement(host.settings.motd, port())
                .getBytes(StandardCharsets.UTF_8);
        try (DatagramSocket socket = new DatagramSocket()) {
            socket.setBroadcast(true);
            InetAddress[] to = {InetAddress.getByName(GROUP), InetAddress.getByName("255.255.255.255"),
                InetAddress.getLoopbackAddress()};
            while (open) {
                for (InetAddress address : to) {
                    send(socket, new DatagramPacket(message, message.length, address, PORT));
                }
                Thread.sleep(1500);
            }
        } catch (IOException error) {
            host.log("LAN announcement stopped: " + error);
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
        }
    }

    /** One announcement; a network that refuses one kind of address keeps the others. */
    private static void send(DatagramSocket socket, DatagramPacket packet) {
        try {
            socket.send(packet);
        } catch (IOException error) {
            // that address is not reachable here
        }
    }

    void close() {
        open = false;
        try {
            server.close();
        } catch (IOException error) {
            host.log("closing the listener: " + error);
        }
    }
}
