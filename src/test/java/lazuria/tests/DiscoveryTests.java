package lazuria.tests;

import static lazuria.tests.RunTests.check;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.TreeMap;
import lazuria.core.archive.Jars;
import lazuria.core.discovery.ArchiveFile;
import lazuria.core.discovery.Discovery;
import lazuria.api.Archive;
import lazuria.api.Environment;
import lazuria.api.Side;

/** Discovery order: jar-mods in list order, then {@code mods/} by name; Fabric mods belong to the host. */
public final class DiscoveryTests {
    private DiscoveryTests() {
    }

    public static void testJarModsInListOrderThenModsByName() throws Exception {
        Path game = Files.createTempDirectory("lazuria-discovery");
        Files.createDirectories(game.resolve("mods"));
        Files.createDirectories(game.resolve("jarmods"));
        archive(game.resolve("jarmods/z.zip"), "z.class");
        archive(game.resolve("jarmods/a.zip"), "a.class");
        archive(game.resolve("mods/b.zip"), "mod_B.class");
        archive(game.resolve("mods/A.jar"), "mod_A.class");
        archive(game.resolve("mods/fabric.jar"), "fabric.mod.json");
        Files.write(game.resolve("mods/notes.txt"), new byte[] {1});
        Files.write(game.resolve(lazuria.launch.JarMods.LIST),
                Arrays.asList("# install order", "jarmods/z.zip", "", "jarmods/a.zip"), StandardCharsets.UTF_8);
        List<ArchiveFile> found = Discovery.discover(environment(game));
        String names = "";
        for (ArchiveFile archive : found) {
            names += archive.fileName() + ":" + archive.origin() + " ";
        }
        check(names.equals("z.zip:JARMODS a.zip:JARMODS A.jar:MODS b.zip:MODS fabric.jar:HOST "), names);
        check(found.get(1).order() == 1 && found.get(0).entries().equals(Arrays.asList("z.class")), "order");
        check(found.get(2).origin() == Archive.Origin.MODS, "mods origin");
    }

    /** A released archive no longer holds its bytes and reads each entry from its file again. */
    public static void testAReleasedArchiveReadsItsEntriesFromItsFile() throws Exception {
        Path game = Files.createTempDirectory("lazuria-release");
        Path jar = game.resolve("mod.zip");
        TreeMap<String, byte[]> entries = new TreeMap<>();
        entries.put("mod_A.class", new byte[] {1, 2, 3});
        entries.put("a/b.png", new byte[] {4});
        Jars.write(jar, entries);
        ArchiveFile archive = ArchiveFile.open(jar, Archive.Origin.MODS, 0);
        archive.release();
        check(Arrays.equals(archive.read("mod_A.class"), new byte[] {1, 2, 3})
                && Arrays.equals(archive.read("a/b.png"), new byte[] {4}), "the entries come from the file");
        check(archive.has("a/b.png") && !archive.has("c.png") && archive.entries().size() == 2, "its names stay");
        boolean refused = false;
        try {
            archive.entryMap();
        } catch (IllegalStateException expected) {
            refused = true;
        }
        check(refused, "its entry map is gone");
        ArchiveFile memory = new ArchiveFile("m.zip", game.resolve("absent.zip"), "0", Archive.Origin.MODS, 0, entries);
        memory.release();
        check(memory.entryMap() == entries, "an archive without its file keeps its bytes");
    }

    /**
     * A Fabric mod beside jar-mods runs the game under intermediary names: Fabric Loader remaps a mod's
     * intermediary names only in development, and under official names its first game class failed to load
     * (the mixed-host acceptance, {@code src/playtest/probes/accept}). The loader's own archive and one an adapter
     * withholds do not count.
     */
    public static void testAFabricModBesideJarModsRunsUnderIntermediaryNames() throws Exception {
        Path game = Files.createTempDirectory("lazuria-names");
        Files.createDirectories(game.resolve("mods"));
        Files.createDirectories(game.resolve("jarmods"));
        archive(game.resolve("jarmods/forge.zip"), "forge/ForgeHooks.class");
        Files.write(game.resolve(lazuria.launch.JarMods.LIST), Arrays.asList("jarmods/forge.zip"), StandardCharsets.UTF_8);
        archive(game.resolve("mods/loader.jar"), "fabric.mod.json", "META-INF/services/lazuria.api.Adapter");
        String withheld = System.getProperty(lazuria.launch.PreDiscovery.WITHHELD);
        try {
            check(lazuria.launch.NameMode.choose(game, false).mode.equals("official"),
                    "an adapter archive keeps the jar-mods' official names");
            Path special = game.resolve("mods/special.jar");
            archive(special, "fabric.mod.json");
            System.setProperty(lazuria.launch.PreDiscovery.WITHHELD, "jarmodagent-special=" + special);
            check(lazuria.launch.NameMode.choose(game, false).mode.equals("official"),
                    "a withheld archive is no Fabric mod");
            archive(game.resolve("mods/block.jar"), "fabric.mod.json", "a/Block.class");
            lazuria.launch.NameMode.Choice choice = lazuria.launch.NameMode.choose(game, false);
            check(choice.mode.equals("intermediary") && choice.reason.equals("1 Fabric mods"), choice.reason);
        } finally {
            if (withheld == null) {
                System.clearProperty(lazuria.launch.PreDiscovery.WITHHELD);
            } else {
                System.setProperty(lazuria.launch.PreDiscovery.WITHHELD, withheld);
            }
        }
    }

    static void archive(Path file, String... entries) throws Exception {
        TreeMap<String, byte[]> map = new TreeMap<>();
        for (String entry : entries) {
            map.put(entry, entry.getBytes(StandardCharsets.UTF_8));
        }
        Jars.write(file, map);
    }

    static Environment environment(Path game) {
        return new Environment() {
            @Override
            public String gameVersion() {
                return "b1.7.3";
            }

            @Override
            public Side side() {
                return Side.SERVER;
            }

            @Override
            public String host() {
                return "test";
            }

            @Override
            public Path gameDir() {
                return game;
            }

            @Override
            public Path modsDir() {
                return game.resolve("mods");
            }

            @Override
            public Path configDir() {
                return game.resolve("config");
            }

            @Override
            public Path cacheDir() {
                return game.resolve(".lazuria");
            }

            @Override
            public String property(String key, String fallback) {
                return fallback;
            }
        };
    }
}
