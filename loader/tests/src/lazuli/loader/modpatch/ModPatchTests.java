package lazuli.loader.modpatch;

import java.io.InputStream;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import lazuli.loader.spi.Diagnostics;
import lazuli.loader.spi.Severity;

/** The per-mod patch base: version check by class bytes, one run per guest tick, off after a throw. */
public final class ModPatchTests {
    private static final String TARGET = "lazuli/loader/modpatch/ModPatchTests.class";

    private ModPatchTests() {
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    /** A patch that records the players it ran for, and throws for the player "bad". */
    private static final class Probe extends GuestTickPatch {
        final String hash;
        final List<Object> ran = new ArrayList<>();
        int bound;

        Probe(String hash) {
            this.hash = hash;
        }

        @Override
        public String id() {
            return "probe";
        }

        @Override
        protected Map<String, String> targets() {
            return Collections.singletonMap(TARGET, hash);
        }

        @Override
        protected String version() {
            return "probe 1.0";
        }

        @Override
        protected void bind(ClassLoader game) {
            bound++;
        }

        @Override
        protected void guestTick(Object player, Object minecraft) {
            if ("bad".equals(player)) {
                throw new IllegalStateException("bad player");
            }
            ran.add(player);
        }
    }

    private static List<String> attach(GuestTickPatch patch) {
        List<String> lines = new ArrayList<>();
        patch.diagnostics = new Diagnostics() {
            @Override
            public void log(Severity severity, String message) {
                lines.add(severity + " " + message);
            }

            @Override
            public void report(Severity severity, String code, String subject, String message) {
                lines.add(severity + " " + code + " " + message);
            }

            @Override
            public lazuli.loader.spi.LoaderException fatal(String code, String subject, String message) {
                return new lazuli.loader.spi.LoaderException(code, message);
            }
        };
        return lines;
    }

    private static String sha256() throws Exception {
        try (InputStream in = ModPatchTests.class.getClassLoader().getResourceAsStream(TARGET)) {
            StringBuilder hex = new StringBuilder();
            for (byte b : MessageDigest.getInstance("SHA-256").digest(readAll(in))) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        }
    }

    private static byte[] readAll(InputStream in) throws Exception {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        for (int n = in.read(buffer); n >= 0; n = in.read(buffer)) {
            out.write(buffer, 0, n);
        }
        return out.toByteArray();
    }

    public static void testAMatchingPatchRunsForEachGuestTick() throws Exception {
        Probe p = new Probe(sha256());
        List<String> lines = attach(p);
        ClassLoader game = ModPatchTests.class.getClassLoader();
        p.run("alice", null, game);
        p.run("bob", null, game);
        p.run("alice", null, game);
        check(p.ran.equals(java.util.Arrays.asList("alice", "bob", "alice")), "ran " + p.ran);
        check(p.bound == 1, "bound " + p.bound + " times");
        check(lines.size() == 1 && lines.get(0).contains("applies to probe 1.0"), "lines " + lines);
    }

    public static void testOtherBytesLeaveThePatchOffWithAWarning() throws Exception {
        Probe p = new Probe("0000");
        List<String> lines = attach(p);
        ClassLoader game = ModPatchTests.class.getClassLoader();
        p.run("alice", null, game);
        p.run("bob", null, game);
        check(p.ran.isEmpty() && p.bound == 0, "ran " + p.ran);
        check(lines.size() == 1 && lines.get(0).startsWith("WARNING mod-patch.version"), "lines " + lines);
    }

    public static void testAPatchThatThrowsIsTurnedOffAndReported() throws Exception {
        Probe p = new Probe(sha256());
        List<String> lines = attach(p);
        ClassLoader game = ModPatchTests.class.getClassLoader();
        p.run("alice", null, game);
        p.run("bad", null, game);
        p.run("alice", null, game);
        check(p.ran.equals(Collections.singletonList("alice")), "ran " + p.ran);
        check(lines.get(lines.size() - 1).startsWith("ERROR mod-patch.failed"), "lines " + lines);
    }
}
