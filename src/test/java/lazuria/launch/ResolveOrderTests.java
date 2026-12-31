package lazuria.launch;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** The resolver reads mods/ by file name, so a host and a guest whose folders list it in other orders agree. */
public final class ResolveOrderTests {
    private ResolveOrderTests() {
    }

    /** Archives written out of name order (and listed in that order or its reverse) are still read in name order. */
    public static void testPlanQueryUsesTheGuestTransport() throws IOException {
        String before = System.clearProperty("lazuria.host.join-tls");
        Path game = Files.createTempDirectory("resolve-tls");
        try {
            if (!ResolvePrefs.read(game).joinTls(game).equals("auto")) throw new AssertionError();
            Files.createDirectories(game.resolve("config"));
            Files.write(game.resolve("config/lazuria-loader.properties"), ArchiveCheckTests.bytes("host.join-tls=legacy\n"));
            if (!ResolvePrefs.read(game).joinTls(game).equals("legacy")) throw new AssertionError();
            Files.write(game.resolve("lazuria.toml"), ArchiveCheckTests.bytes("[host]\njoin_tls = \"required\" # local TLS\n"));
            if (!ResolvePrefs.read(game).joinTls(game).equals("required")) throw new AssertionError();
            System.setProperty("lazuria.host.join-tls", "auto");
            if (!ResolvePrefs.read(game).joinTls(game).equals("auto")) throw new AssertionError();
        } finally {
            if (before == null) System.clearProperty("lazuria.host.join-tls");
            else System.setProperty("lazuria.host.join-tls", before);
        }
    }

    public static void testModsAreReadByNameNotByListing() throws Exception {
        Path game = Files.createTempDirectory("resolve-order");
        Files.createDirectories(game.resolve("mods"));
        for (String name : new String[] {"mid.zip", "zeta.zip", "alpha.zip", "beta.zip"}) {
            archive(game.resolve("mods/" + name), "mod_" + name.substring(0, name.indexOf('.')) + ".class");
        }
        List<String> read = new ArrayList<>();
        for (ResolveModFiles file : ResolveMods.find(game, new ArrayList<>(), ResolvePrefs.read(game)).files) {
            read.add(file.archive);
        }
        List<String> sorted = new ArrayList<>(read);
        sorted.sort(null);
        if (read.size() != 4 || !read.equals(sorted)) {
            throw new AssertionError("mods/ read in listing order: " + read);
        }
    }

    public static void testDryPlanReadsSavedChoicesWithoutAskingTheHost() throws IOException {
        Path game = Files.createTempDirectory("local-plan");
        Path mods = Files.createDirectories(game.resolve("mods"));
        Files.write(game.resolve("lazuria.toml"), ArchiveCheckTests.bytes("[host]\njoin = true\n"));
        for (String version : new String[] {"1", "2"}) {
            String json = "{\"id\":\"bench\",\"version\":\"" + version + "\"}";
            Files.write(mods.resolve(version + ".jar"), ArchiveCheckTests.zip("fabric.mod.json", ArchiveCheckTests.bytes(json)));
        }
        Path saved = game.resolve(ResolveSettle.HOST_PLAN);
        java.io.PrintStream before = System.err;
        java.io.ByteArrayOutputStream log = new java.io.ByteArrayOutputStream();
        String server = System.setProperty(ResolveAsk.SERVER, "example:bad");
        try {
            System.setErr(new java.io.PrintStream(log));
            Resolve dry = ResolveLines.plan(game, false, true);
            if (dry.refusals.isEmpty() || log.toString().contains("example:bad") || Files.exists(saved)) {
                throw new AssertionError("dry run asked the host or picked a copy");
            }
            Resolve regular = ResolveLines.plan(game, false, false);
            if (regular.refusals.isEmpty() || !log.toString().contains("port from 1 to 65535")) {
                throw new AssertionError(log.toString());
            }
            Files.write(saved, ArchiveCheckTests.bytes("bench 1\n"));
            Resolve cached = ResolveLines.plan(game, false, true);
            if (!cached.refusals.isEmpty() || !cached.blocked.containsKey("mods/2.jar")) {
                throw new AssertionError(cached.report("f"));
            }
        } finally {
            System.setErr(before);
            if (server == null) {
                System.clearProperty(ResolveAsk.SERVER);
            } else {
                System.setProperty(ResolveAsk.SERVER, server);
            }
        }
    }

    /** A host that says one letter after another without an end holds no launch, and its words are no plan. */
    public static void testASlowHostHoldsNoLaunch() throws Exception {
        try (java.net.ServerSocket host = new java.net.ServerSocket(0, 1, java.net.InetAddress.getLoopbackAddress())) {
            Thread slow = new Thread(() -> {
                try (java.net.Socket guest = host.accept()) {
                    guest.getOutputStream().write(new byte[] {2, 127, 127});
                    while (true) {
                        guest.getOutputStream().write(new byte[] {0, 'x'});
                        Thread.sleep(20);
                    }
                } catch (IOException | InterruptedException left) {
                    return;
                }
            });
            slow.setDaemon(true);
            slow.start();
            long begun = System.nanoTime();
            try {
                ResolveAsk.wholeAnswer("127.0.0.1", host.getLocalPort(), 400, "auto");
                throw new AssertionError("an answer without an end");
            } catch (java.net.SocketTimeoutException late) {
                long millis = (System.nanoTime() - begun) / 1_000_000L;
                if (millis > 5000) {
                    throw new AssertionError("held for " + millis + " ms");
                }
            }
        }
        if (ResolveAsk.shown("a\n\u001b[2Jb").contains("\n") || ResolveAsk.shown("a\u001b").contains("\u001b")
                || ResolveAsk.shown(new String(new char[60000])).length() != 203) {
            throw new AssertionError("a host's words on the console");
        }
    }

    /** What a host said last names a copy that is not here: the launch goes by what is here. */
    public static void testAHostKeepsNoGameFromStarting() throws IOException {
        Path game = Files.createTempDirectory("lying-host");
        Path mods = Files.createDirectories(game.resolve("mods"));
        Files.write(game.resolve("lazuria.toml"), ArchiveCheckTests.bytes("[host]\njoin = true\n"));
        Files.write(mods.resolve("machines-beta.zip"), ArchiveCheckTests.zip("mod_Machines.class", new byte[] {1}));
        Files.write(mods.resolve("machines.jar"), ArchiveCheckTests.zip("fabric.mod.json",
                ArchiveCheckTests.bytes("{\"id\":\"machines\",\"version\":\"1\",\"name\":\"Machines\"}")));
        Files.write(game.resolve(ResolveSettle.HOST_PLAN), ArchiveCheckTests.bytes("machines no-such-copy\n"));
        List<String> said = new ArrayList<>();
        for (String[] refusal : ResolveLines.plan(game, false, true).refusals) {
            said.add(String.join(" ", refusal));
        }
        if (said.stream().anyMatch(line -> line.contains("no-such-copy") || line.startsWith("mods.same-mod-host"))) {
            throw new AssertionError("a host's word refuses the launch: " + said);
        }
    }

    private static void archive(Path path, String... entries) throws IOException {
        try (OutputStream out = Files.newOutputStream(path); ZipOutputStream zip = new ZipOutputStream(out)) {
            for (String entry : entries) {
                zip.putNextEntry(new ZipEntry(entry));
                zip.write(ModEntryTests.entry(entry.replace(".class", ""), false));
                zip.closeEntry();
            }
        }
    }

    /** 1.2.5 mods' blocks are numbered from 4095 down: their guests need the high bytes without a setting. */
    public static void testMods125CarryWideIds() {
        java.util.Set<String> none = java.util.Collections.emptySet();
        java.util.Set<String> era = java.util.Collections.singleton("bridge-1.2.5");
        if (!ResolveIds.wide(era, none, false) || ResolveIds.wide(era, none, true)
                || ResolveIds.wide(java.util.Collections.singleton("classic"), none, false)) {
            throw new AssertionError("wide ids for the wrong games");
        }
    }

    public static void testTheJarsOfJavaAgentsAreFound() {
        java.util.List<java.nio.file.Path> found = lazuria.launch.inputs.AgentOptions.jars(java.util.Arrays.asList("-Xmx1g",
                "-javaagent:agent/ears.jar", "-Dx=-javaagent:no.jar", "-javaagent:/opt/other.jar=port=80"));
        if (!found.equals(java.util.Arrays.asList(java.nio.file.Paths.get("agent/ears.jar").toAbsolutePath(),
                java.nio.file.Paths.get("/opt/other.jar").toAbsolutePath()))) {
            throw new AssertionError(found);
        }
    }
}
