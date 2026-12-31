package lazuria.tools.installer;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Queue;
import java.util.function.Function;

/** Exercise decisions without touching the public ACME service or downloading a helper. */
public final class HostTlsTests {
    private HostTlsTests() { }

    private static Path profile() throws IOException {
        Path dir = Files.createTempDirectory("tls-profile");
        Files.write(dir.resolve("lazuria.toml"), ArchiveWriter.utf8("\uFEFF[host]\r\nplayer_tls = true # mandatory\r\n"));
        return dir;
    }

    public static void testFriendsNetworkSelection() throws IOException {
        Path dir = profile();
        Files.write(dir.resolve("lazuria.toml"), ArchiveWriter.utf8("[host]\nnetwork_from_properties = true\n"));
        Files.write(dir.resolve("server.properties"), ArchiveWriter.utf8("server-ip=\n"));
        if (HostTls.enabled(dir)) throw new AssertionError("Automatic binding must not enroll in ACME");
        for (String choice : new String[] {"auto", "local", "vpn", "tls", "typo"}) {
            Files.write(dir.resolve("server.properties"), ArchiveWriter.utf8("lazuria-network=" + choice + "\n"));
            try {
                boolean tls = HostTls.enabled(dir);
                if (choice.equals("typo") || tls != choice.equals("tls")) throw new AssertionError(choice);
            } catch (IOException rejected) {
                if (!choice.equals("typo")) throw rejected;
            }
        }
    }

    private static Function<String, String> answers(String... input) {
        Queue<String> lines = new ArrayDeque<>(Arrays.asList(input));
        return prompt -> {
            if (lines.isEmpty()) throw new AssertionError("Unexpected prompt " + prompt);
            return lines.remove();
        };
    }

    public static void testNoDownloadsWithoutInteractiveConsent() throws Exception {
        Path dir = profile();
        for (String[] replies : new String[][] {{"n"}, {""}, {"yes", "game.example.org", "test@example.org", "", "no"},
                {"y", "game.example.org", "test@example.org", "", ""}}) {
            try {
                HostTls.configure(dir, answers(replies));
                throw new AssertionError();
            } catch (IOException expected) {
                if (!expected.getMessage().contains("canceled")) throw expected;
            }
        }
        try {
            HostTls.configure(dir, null);
            throw new AssertionError("headless consent");
        } catch (IOException expected) {
            if (!expected.getMessage().contains("terminal")) throw expected;
        }
        if (Files.exists(dir.resolve("auth"))) throw new AssertionError("wrote before approval");
    }

    public static void testLeaveManualAndPlainProfilesAlone() throws Exception {
        Path manual = profile();
        Files.createFile(Files.createDirectory(manual.resolve("auth")).resolve("server.p12"));
        HostTls.configure(manual, answers());
        Path plain = Files.createTempDirectory("plain");
        HostTls.configure(plain, answers());
        Files.write(plain.resolve("lazuria.toml"), ArchiveWriter.utf8("[host]\nplayer_tls = false\n"));
        HostTls.configure(plain, answers());
    }

    public static void testOneTimeSetupRetainsSettingsAndSecret() throws Exception {
        Path dir = profile();
        Path auth = Files.createDirectory(dir.resolve("auth"));
        Files.createFile(auth.resolve(HostJava.windows() ? "lego.exe" : "lego"));
        HostTls.configure(dir, answers("Game.Example.org", "test@example.org", "", "ACCEPT"));
        Path file = auth.resolve("acme.properties");
        byte[] first = Files.readAllBytes(file);
        String values = new String(first, StandardCharsets.US_ASCII);
        if (!values.contains("address=game.example.org\n") || !values.contains("http_port=8080\n")
                || !values.contains("accept_tos=true\n")) throw new AssertionError("missing setup values");
        HostTls.configure(dir, answers());
        HostTls.configure(dir, null);
        if (!Arrays.equals(first, Files.readAllBytes(file))) throw new AssertionError("overwrote operator settings");
        ProcessBuilder child = HostSecret.game(new ProcessBuilder(), dir);
        String key = child.environment().get("LAZURIA_TLS_PASSWORD");
        if (key == null || key.isEmpty() || values.contains(key)) throw new AssertionError("invalid secret");
        if (!key.equals(HostSecret.game(new ProcessBuilder(), dir).environment().get("LAZURIA_TLS_PASSWORD"))) {
            throw new AssertionError("secret rotated on startup");
        }
        if (HostSecret.needsFile() != Files.exists(auth.resolve("acme.password"))) throw new AssertionError("secret mode");
    }
}
