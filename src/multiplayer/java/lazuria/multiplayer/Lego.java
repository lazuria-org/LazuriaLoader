package lazuria.multiplayer;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFileAttributeView;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Locale;
import java.util.Properties;
import java.util.concurrent.TimeUnit;

/** Optional server-only HTTP-01 issuer. Only an explicit local configuration can enable it. */
class Lego {
    private static final String WINDOWS = "73029398d87a666f6a3f1632d033a6ba720ff6a540e40e5950294ed24a9c9eb9";
    private static final String LINUX = "36a80202a16d3c075830e149d2427cf9c37399530c6529c5e8da2c02c7bd9138";
    final Path state;
    final String address;
    private final String email;
    final int port;
    private final boolean ip;

    static Lego read(Path store) throws IOException {
        Path configuration = store.resolveSibling("acme.properties");
        if (Files.notExists(configuration)) {
            if (!Files.notExists(store.resolveSibling("acme"))) throw new IOException("Restore auth/acme.properties");
            return null;
        }
        if (!Files.notExists(store)) throw new IOException("Choose manual server.p12 or ACME, never both");
        Properties settings = new Properties();
        try (InputStream input = Files.newInputStream(configuration)) {
            settings.load(input);
        }
        return new Lego(configuration.resolveSibling("acme").toAbsolutePath(), settings);
    }

    Lego(Path state, Properties settings) throws IOException {
        this.state = state;
        for (String key : settings.stringPropertyNames()) {
            if (!Arrays.asList("address", "email", "accept_tos", "http_port").contains(key)) {
                throw new IOException("Unknown key in auth/acme.properties: " + key);
            }
        }
        if (!"true".equals(settings.getProperty("accept_tos"))) {
            throw new IOException("Read the Let's Encrypt subscriber agreement before setting accept_tos=true");
        }
        address = settings.getProperty("address", "").trim().toLowerCase(Locale.ROOT);
        email = settings.getProperty("email", "").trim();
        if (!email.matches("[A-Za-z0-9_.+%-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,63}")) throw new IOException("Check ACME email");
        String number = settings.getProperty("http_port", "8080").trim();
        if (!number.matches("[0-9]{1,5}") || (port = Integer.parseInt(number)) < 1 || port > 65535) {
            throw new IOException("Invalid ACME http_port");
        }
        ip = address.matches("[0-9.]+");
        if (ip) {
            if (!address.matches("[0-9]{1,3}(\\.[0-9]{1,3}){3}")) throw new IOException("Expected a public IPv4 address");
            for (String octet : address.split("\\.")) {
                if (Integer.parseInt(octet) > 255) throw new IOException("Invalid IPv4 address");
            }
            InetAddress literal = InetAddress.getByName(address);
            if (address.startsWith("0.") || (literal.getAddress()[0] & 255) >= 240
                    || !literal.getHostAddress().equals(address) || literal.isAnyLocalAddress() || literal.isLoopbackAddress()
                    || literal.isSiteLocalAddress() || literal.isLinkLocalAddress() || literal.isMulticastAddress()
                    || (literal.getAddress()[0] == 100 && (literal.getAddress()[1] & 192) == 64)) {
                throw new IOException("ACME requires a public address");
            }
        } else if (address.length() > 253 || !address.matches("([a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?\\.)+[a-z]{2,63}")) {
            throw new IOException("Give one DNS name or public IPv4 address without a port");
        }
        if (Files.notExists(state)) Files.createDirectory(state);
        if (!Files.isDirectory(state, LinkOption.NOFOLLOW_LINKS)) throw new IOException("ACME needs a private directory");
        if (Files.getFileAttributeView(state, PosixFileAttributeView.class) != null) {
            Files.setPosixFilePermissions(state, PosixFilePermissions.fromString("rwx------"));
        }
    }

    Path candidate() { return state.resolve("certificates").resolve(address + ".pfx"); }

    ProcessBuilder acmeProcess() throws IOException, GeneralSecurityException {
        boolean windows = java.io.File.separatorChar == '\\';
        Path tool = state.resolveSibling(windows ? "lego.exe" : "lego");
        if (!Files.isRegularFile(tool, LinkOption.NOFOLLOW_LINKS) || !Files.isExecutable(tool)) {
            throw new IOException("Install lego 5.10.3 under auth/ for this server");
        }
        MessageDigest hash = MessageDigest.getInstance("SHA-256");
        try (InputStream in = Files.newInputStream(tool)) {
            byte[] block = new byte[65536];
            for (int n; (n = in.read(block)) >= 0;) hash.update(block, 0, n);
        }
        StringBuilder hex = new StringBuilder();
        for (byte b : hash.digest()) hex.append(String.format(Locale.ROOT, "%02x", b & 255));
        if (!hex.toString().equals(windows ? WINDOWS : LINUX)) throw new IOException("Unexpected lego SHA-256");
        ProcessBuilder command = new ProcessBuilder(tool.toString(), "--log.format", "text", "--log.level", "info",
                "run", "--server", "https://acme-v02.api.letsencrypt.org/directory",
                "--accept-tos", "--email", email, "--domains", address, "--http", "--http.address", ":" + port,
                "--path", state.toString(), "--pfx", "--pfx.format", "SHA256", "--http-timeout", "30", "--cert.timeout", "120");
        if (ip) command.command().addAll(Arrays.asList("--profile", "shortlived"));
        command.directory(state.toFile());
        command.environment().keySet().retainAll(Arrays.asList("SystemRoot", "SYSTEMROOT", "WINDIR", "TEMP", "TMP", "TMPDIR"));
        command.environment().put("LEGO_PFX_PASSWORD", password());
        command.redirectErrorStream(true);
        return command;
    }

    static String password() {
        String secret = System.getenv("LAZURIA_TLS_PASSWORD");
        if (secret == null || secret.isEmpty()) throw new IllegalStateException("Set LAZURIA_TLS_PASSWORD for TLS");
        return secret;
    }

    void check() throws IOException, GeneralSecurityException {
        ProcessBuilder command = acmeProcess();
        Path output = Files.createTempFile(state, "check-", ".tmp");
        try {
            run(command.redirectOutput(output.toFile()).start());
            AcmeStatus.record(this, output);
        } finally {
            Files.deleteIfExists(output);
        }
    }

    private void run(Process process) throws IOException {
        try {
            if (!process.waitFor(10, TimeUnit.MINUTES) || process.exitValue() != 0) {
                throw new IOException("ACME failed. Check the address, DNS and forwarding from public TCP 80 to local port "
                        + port + ". External access was not confirmed on this attempt.");
            }
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
            throw new IOException("ACME check interrupted", stopped);
        } finally {
            if (process.isAlive()) process.destroyForcibly();
        }
    }
}
