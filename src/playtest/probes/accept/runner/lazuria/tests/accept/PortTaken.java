package lazuria.tests.accept;

import java.net.InetAddress;
import java.net.ServerSocket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Rule {@code dedicated.port-taken}: a host whose port another program has, and one told to listen on an address this
 * machine has not. Each names the reason and the setting on its console, ends with 5, and has made no world.
 */
public final class PortTaken {
    private static final int ENDED = 5;

    private PortTaken() {
    }

    public static void main(Path root, String[] args) throws Exception {
        AcceptInputs in = new AcceptInputs(root);
        Path run = root.resolve("target/loader/accept/port-taken");
        MixedHost.delete(run);
        FixtureBuild fixtures = new FixtureBuild(in, run.resolve("fixtures"));
        try (ServerSocket other = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            ends(in, fixtures, run.resolve("taken"), "127.0.0.1", other.getLocalPort(), "has port " + other.getLocalPort()
                    + ". End that one, or set another server-port in server.properties.");
        }
        ends(in, fixtures, run.resolve("elsewhere"), "192.0.2.1", MixedHost.freePort(), "This machine has no address 192.0.2.1.");
        System.out.println("port taken acceptance: PASS (" + run + ")");
    }

    private static void ends(AcceptInputs in, FixtureBuild fixtures, Path dir, String address, int port, String says)
            throws Exception {
        Peer host = new Peer("host", dir);
        host.install(in, fixtures, List.of(fixtures.fabricMod), List.of());
        host.writeFile("server.properties", "server-ip=" + address + "\nserver-port=" + port
                + "\nlevel-name=world\nlevel-seed=1\nonline-mode=false\nallow-nether=false\n");
        try {
            host.start(in, in.java8(), List.of(), List.of(), "lazuria.launch.Launch", "host", "--gameDir", host.game.toString());
            int exit = host.waitFor(120);
            if (exit != ENDED || !host.logText().contains("FAILED TO BIND TO PORT! " + address + ":" + port)
                    || !host.logText().contains(says)) {
                throw new AssertionError("the host at " + address + ":" + port + " ended with " + exit + " and said:\n" + host.logText());
            }
            if (Files.exists(host.game.resolve("saves/world"))) {
                throw new AssertionError("the host at " + address + ":" + port + " made a world before it ended");
            }
        } finally {
            host.stop();
        }
    }
}
