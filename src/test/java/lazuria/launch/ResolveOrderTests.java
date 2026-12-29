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

    private static void archive(Path path, String... entries) throws IOException {
        try (OutputStream out = Files.newOutputStream(path); ZipOutputStream zip = new ZipOutputStream(out)) {
            for (String entry : entries) {
                zip.putNextEntry(new ZipEntry(entry));
                zip.write(ModEntryTests.entry(entry.replace(".class", ""), false));
                zip.closeEntry();
            }
        }
    }
}
