package lazuria.multiplayer.game.server;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;

/**
 * A dedicated host that cannot listen says so to its owner and ends (rule {@code dedicated.port-taken}). It asks before the
 * game starts, so a second host in a running one's folder never opens that one's world: the world's lock would pass to it,
 * and the first could not save.
 */
final class TakenPort {
    /** The exit code; 3 and 4 are a crash's. */
    private static final int ENDED = 5;

    private TakenPort() {
    }

    /** Ends the host when its address and port cannot be listened on. */
    static void check(String bind, int port) {
        try (ServerSocket socket = new ServerSocket()) {
            socket.setReuseAddress(true);
            socket.bind(new InetSocketAddress(InetAddress.getByName(bind), port));
        } catch (IOException error) {
            end(bind, port, error);
        }
    }

    /** It was taken while a dedicated host's game started; a world opened to the LAN goes on without guests. */
    static void takenMeanwhile(HostSettings settings, IOException error) {
        if (settings.dedicated()) {
            end(settings.bind, settings.port, error);
        }
    }

    private static void end(String bind, int port, IOException error) {
        System.out.println("[host] **** FAILED TO BIND TO PORT! " + bind + ":" + port + " (" + error + ")");
        System.out.println(here(bind) ? "[host] Another program, or a second host, has port " + port + ". End that one, or set another"
                + " server-port in server.properties." : "[host] This machine has no address " + bind
                + ". Leave server-ip in server.properties empty, or set one of this machine's.");
        System.out.println("[host] The host ends.");
        System.out.flush();
        Runtime.getRuntime().halt(ENDED);
    }

    /** Whether the address is one of this machine's: any port of it can be had then. */
    private static boolean here(String bind) {
        try (ServerSocket socket = new ServerSocket()) {
            socket.bind(new InetSocketAddress(InetAddress.getByName(bind), 0));
            return true;
        } catch (IOException none) {
            return false;
        }
    }
}
