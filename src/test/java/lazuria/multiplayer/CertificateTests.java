package lazuria.multiplayer;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/** All tests stop before launching a helper. The network test uses a private Pebble CA. */
public final class CertificateTests {
    private CertificateTests() { }

    public static void testCertificateAutomationRequiresExplicitConsent() throws IOException {
        Path root = Files.createTempDirectory("acme");
        Path store = root.resolve("server.p12");
        if (Lego.read(store) != null) throw new AssertionError();
        Properties options = options();
        options.remove("accept_tos");
        refused(root, options);
        options = options();
        options.setProperty("command", "ignored");
        refused(root, options);
        if (Files.exists(root.resolve("acme"))) throw new AssertionError("premature creation");
    }

    public static void testRejectInvalidAcmeNamesAndPorts() throws IOException {
        Path root = Files.createTempDirectory("acme");
        for (String value : new String[] {"localhost", "127.0.0.1", "999.0.0.1", "0.0.0.8", "192.168.1.2", "10.1.1.1", "100.64.0.3",
                "*.example.org", "example.org:443", ".example.org", "../outside", "example.org,other.org", "http://host"}) {
            Properties options = options();
            options.setProperty("address", value);
            refused(root, options);
        }
        for (String port : new String[] {"0", "65536", "1:2", "-5", "http"}) {
            Properties options = options();
            options.setProperty("http_port", port);
            refused(root, options);
        }
    }

    public static void testManagedAndManualCredentialsAreSeparate() throws Exception {
        Path root = Files.createTempDirectory("acme");
        Path config = root.resolve("acme.properties");
        Path store = root.resolve("server.p12");
        try (java.io.OutputStream output = Files.newOutputStream(config)) {
            options().store(output, null);
        }
        Lego lego = Lego.read(store);
        if (!lego.candidate().equals(root.resolve("acme/certificates/game.example.org.pfx"))) throw new AssertionError();
        Files.createFile(store);
        try {
            Lego.read(store);
            throw new AssertionError("mixed profiles");
        } catch (IOException expected) {
            if (!expected.getMessage().contains("manual")) throw expected;
        }
        Files.delete(config);
        try {
            Lego.read(store);
            throw new AssertionError("missing settings");
        } catch (IOException expected) {
            if (!expected.getMessage().contains("Restore")) throw expected;
        }
    }

    public static void testUnknownBinaryIsRejectedBeforeExecution() throws Exception {
        Path root = Files.createTempDirectory("acme");
        Lego lego = new Lego(root.resolve("acme"), options());
        Path tool = Files.createFile(root.resolve(java.io.File.separatorChar == '\\' ? "lego.exe" : "lego"));
        tool.toFile().setExecutable(true, true);
        try {
            lego.acmeProcess();
            throw new AssertionError("unverified helper");
        } catch (IOException expected) {
            if (!expected.getMessage().contains("lego")) throw expected;
        }
    }

    private static Properties options() {
        Properties options = new Properties();
        options.setProperty("address", "Game.Example.org");
        options.setProperty("email", "admin@example.org");
        options.setProperty("accept_tos", "true");
        return options;
    }

    private static void refused(Path root, Properties options) {
        try {
            new Lego(root.resolve("acme"), options);
            throw new AssertionError("unexpected ACME configuration");
        } catch (IOException expected) {
            // Invalid configuration is rejected before the client runs.
        }
    }
}
