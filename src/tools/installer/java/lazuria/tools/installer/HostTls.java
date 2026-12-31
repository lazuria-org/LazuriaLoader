package lazuria.tools.installer;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Locale;
import java.util.function.Function;

/** Only the operator at a real terminal can opt a TLS profile into automatic issuance. */
final class HostTls {
    private HostTls() { }

    static void prepare(Path dir) throws IOException, InterruptedException {
        java.io.Console terminal = System.console();
        configure(dir, terminal == null ? null : prompt -> terminal.readLine("%s ", prompt));
    }

    static boolean enabled(Path dir) throws IOException {
        Path file = dir.resolve("lazuria.toml");
        if (!Files.isRegularFile(file)) return false;
        boolean host = false;
        for (String raw : Files.readAllLines(file, StandardCharsets.UTF_8)) {
            String line = raw.replace("\uFEFF", "").split("#", 2)[0].trim();
            if (line.startsWith("[")) host = line.matches("\\[\\s*host\\s*\\]");
            if (host && line.matches("network_from_properties\\s*=\\s*true")) {
                java.util.Properties props = new java.util.Properties();
                try (java.io.Reader reader = Files.newBufferedReader(dir.resolve("server.properties"),
                        StandardCharsets.ISO_8859_1)) {
                    props.load(reader);
                }
                String mode = props.getProperty("lazuria-network", "auto").trim();
                if ("tls".equals(mode)) return true;
                if (!"auto".equals(mode) && !"vpn".equals(mode) && !"local".equals(mode)) {
                    throw new IOException("Set lazuria-network=auto, local, vpn or tls in server.properties.");
                }
            }
            if (host && line.matches("player_tls\\s*=\\s*true")) return true;
        }
        return false;
    }

    static void configure(Path dir, Function<String, String> input) throws IOException, InterruptedException {
        Path auth = dir.resolve("auth");
        if (!enabled(dir) || Files.exists(auth.resolve("server.p12"))) return;
        if (Files.isSymbolicLink(auth)) throw new IOException("Use a private auth directory on this server.");
        Path config = auth.resolve("acme.properties");
        boolean fresh = Files.notExists(config, LinkOption.NOFOLLOW_LINKS);
        boolean install = Files.notExists(auth.resolve(HostJava.windows() ? "lego.exe" : "lego"));
        boolean cached = Files.isRegularFile(auth.resolve("acme/active.p12"));
        if (fresh && !Files.notExists(auth.resolve("acme"))) {
            throw new IOException("Restore auth/acme.properties for the existing ACME identity.");
        }
        if (!fresh && !install) return;
        if (input == null) {
            if (!fresh && cached) return; // Start on the saved certificate and report renewal errors.
            throw new IOException("TLS is required. Run java -jar server.jar in a terminal to set up ACME. "
                    + "For unattended startup, configure auth/acme.properties and install lego first.");
        }
        HostBanner.say("TLS 1.3 | Automatic certificates from Let's Encrypt");
        if (install && !yes(input.apply("Download and install lego 5.10.3 in auth/ on this server only? [y/N]"))) {
            if (cached) {
                HostBanner.say("Installation declined. Renewal requires lego. Checking the saved certificate.");
                return;
            }
            throw new IOException("Installation canceled. This server still requires TLS.");
        }
        String settings = fresh ? settings(input) : null;
        if (install) HostAcme.install(dir, false);
        if (fresh) {
            HostSecret.create(auth);
            Files.write(config, settings.getBytes(StandardCharsets.US_ASCII), StandardOpenOption.CREATE_NEW);
            HostBanner.say("Saved auth/acme.properties. Use java -jar server.jar for future starts.");
        }
    }

    private static String settings(Function<String, String> input) throws IOException {
        HostBanner.say("Use a domain name or public IPv4 address you control. It will appear in public certificate logs.");
        HostBanner.say("Forward public TCP port 80 to the local HTTP port. The game uses a separate port.");
        String address = field(input, "Domain name or public IPv4 address (without port):", null).toLowerCase(Locale.ROOT);
        if (!validName(address)) throw new IOException("Invalid address. Enter a domain name or public IPv4 address without a port.");
        String email = field(input, "Administrator email:", null);
        if (!email.matches("[A-Za-z0-9_.+%-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,63}")) throw new IOException("Invalid email address.");
        String port = field(input, "Local HTTP-01 challenge port [8080]:", "8080");
        if (!port.matches("[0-9]{1,5}") || Integer.parseInt(port) < 1 || Integer.parseInt(port) > 65535) {
            throw new IOException("Enter a port number from 1 to 65535.");
        }
        HostBanner.say("Certificate for " + address + " | Public TCP 80 -> local port " + port);
        HostBanner.say("Review the Let's Encrypt subscriber agreement at https://letsencrypt.org/repository/");
        if (HostSecret.needsFile()) HostBanner.say("The server will generate a password and save it in auth/acme.password.");
        String consent = input.apply("Type ACCEPT to agree to the terms and authorize certificate issuance and renewal:");
        if (consent == null || !"ACCEPT".equalsIgnoreCase(consent.trim())) {
            throw new IOException("Setup canceled. No certificate was requested.");
        }
        return "address=" + address + "\nemail=" + email + "\nhttp_port=" + port + "\naccept_tos=true\n";
    }

    private static boolean yes(String answer) {
        return answer != null && answer.trim().matches("(?i)y|yes");
    }

    private static String field(Function<String, String> input, String prompt, String fallback) throws IOException {
        String value = input.apply(prompt);
        if (value == null) throw new IOException("Setup interrupted.");
        return value.trim().isEmpty() && fallback != null ? fallback : value.trim();
    }

    private static boolean validName(String address) throws IOException {
        if (address.matches("[0-9]{1,3}(\\.[0-9]{1,3}){3}")) {
            for (String octet : address.split("\\.")) if (Integer.parseInt(octet) > 255) return false;
            java.net.InetAddress ip = java.net.InetAddress.getByName(address);
            byte[] bytes = ip.getAddress();
            return ip.getHostAddress().equals(address) && bytes[0] != 0 && (bytes[0] & 255) < 224
                    && !ip.isSiteLocalAddress() && !ip.isLoopbackAddress() && !ip.isLinkLocalAddress()
                    && !(bytes[0] == 100 && (bytes[1] & 192) == 64);
        }
        return address.length() <= 253 && address.matches("([a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?\\.)+[a-z]{2,63}");
    }
}
