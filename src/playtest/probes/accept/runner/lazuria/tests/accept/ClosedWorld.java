package lazuria.tests.accept;

import java.nio.file.Path;
import java.util.List;

/**
 * Rule {@code dedicated.closed-world}: a mod closes a dedicated host's world, as one that takes a crash back to the
 * title does. The host has nothing left to serve: it says so and exits with 3.
 */
public final class ClosedWorld {
    private ClosedWorld() {
    }

    public static void main(Path root, String[] args) throws Exception {
        AcceptInputs in = new AcceptInputs(root);
        Path run = root.resolve("target/loader/accept/closed-world");
        MixedHost.delete(run);
        FixtureBuild fixtures = new FixtureBuild(in, run.resolve("fixtures"));
        Peer host = new Peer("host", run.resolve("host"));
        host.install(in, fixtures, List.of(fixtures.fabricMod), List.of());
        host.writeFile("server.properties", "server-ip=127.0.0.1\nserver-port=" + MixedHost.freePort()
                + "\nlevel-name=world\nlevel-seed=1\nonline-mode=false\nallow-nether=false\n");
        try {
            host.start(in, in.java8(), List.of(), List.of("-Dlzfix.close=60"), "lazuria.launch.Launch", "host",
                    "--gameDir", host.game.toString());
            host.await("LZFIX closes the world", 120);
            int exit = host.waitFor(20);
            if (exit != 3) {
                throw new AssertionError("a host whose world closed ended with " + exit + ", not 3");
            }
            host.await("[host] crashed: the world closed", 1);
        } finally {
            host.stop();
        }
        System.out.println("closed world acceptance: PASS (" + run + ")");
    }
}
