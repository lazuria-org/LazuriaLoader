package lazuria.tests.accept;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Properties;
import java.util.stream.Stream;

/**
 * The oracle's per-case ledger ({@code $ORACLE125_HOME/ledger/<case>.properties}): each case's verdict, recorded as
 * it finishes, keyed by a hash of what it ran on. The original's traces depend on the case, the driver and the
 * pinned game and mods only ({@link #oracleKey}), so they are kept and reused while the bridge changes; a verdict
 * holds for its {@link #bridgeKey}, which adds the loader build. A run skips a case whose MATCH still holds (resume),
 * and a divergence is played once more alone: if the second play matches, the case is FLAKY, which is a bug.
 */
final class CaseLedger {
    final Path file;
    final Properties entry = new Properties();

    CaseLedger(Path home, String name) throws IOException {
        file = home.resolve("ledger/" + name + ".properties");
        if (Files.exists(file)) {
            try (InputStream in = Files.newInputStream(file)) {
                entry.load(in);
            }
        }
    }

    boolean holds(String bridgeKey) {
        return bridgeKey.equals(entry.getProperty("bridgeKey")) && "MATCH".equals(entry.getProperty("verdict"));
    }

    void record(String oracleKey, String bridgeKey, String verdict, TraceCompare compare) throws IOException {
        entry.clear();
        entry.setProperty("oracleKey", oracleKey);
        entry.setProperty("bridgeKey", bridgeKey);
        entry.setProperty("verdict", verdict);
        entry.setProperty("random", String.join(" | ", compare.random));
        entry.setProperty("firstTick", String.valueOf(compare.firstTick));
        entry.setProperty("differences", String.join("\n", compare.differences));
        Files.createDirectories(file.getParent());
        try (OutputStream out = Files.newOutputStream(file)) {
            entry.store(out, "oracle125 case ledger");
        }
    }

    /** The oracle's key: the case, the driver's sources (as built, {@link #sources}), the mods and the descriptor. */
    static String oracleKey(String sources, Path caseFile, List<Path> mods, Path pins) throws IOException {
        MessageDigest digest = digest();
        digest.update(Files.readAllBytes(caseFile));
        digest.update(sources.getBytes());
        for (Path mod : mods) {
            digest.update(AcceptInputs.sha256(mod).getBytes());
        }
        digest.update(Files.readAllBytes(pins));
        if (!Oracle125.SPEED.equals("5")) { // a mod that acts once a frame acts at other ticks when the game runs faster
            digest.update(("speed " + Oracle125.SPEED).getBytes());
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    /** The hash of the driver's sources, taken once as the run builds the driver: a later edit is the next run's. */
    static String sources(Path root) throws IOException {
        MessageDigest digest = digest();
        for (String dir : List.of("src/playtest/probes/accept/guest/lazuria/tests/accept/guest/scenario",
                "src/playtest/probes/oracle125")) {
            try (Stream<Path> walk = Files.walk(root.resolve(dir))) {
                for (Path p : walk.filter(Files::isRegularFile).sorted().toList()) {
                    digest.update(Files.readAllBytes(p));
                }
            }
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    /** The bridge's key: the oracle's, the loader build and the guest driver as built. */
    static String bridgeKey(String oracleKey, Path loaderJar, Path guestDriver) throws IOException {
        MessageDigest digest = digest();
        digest.update(oracleKey.getBytes());
        digest.update(AcceptInputs.sha256(loaderJar).getBytes());
        digest.update(AcceptInputs.sha256(guestDriver).getBytes());
        return HexFormat.of().formatHex(digest.digest());
    }

    private static MessageDigest digest() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException(error);
        }
    }
}
