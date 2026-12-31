package lazuria.tools.installer;

import static lazuria.tools.installer.PackTests.check;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.zip.ZipFile;

public final class HostJarTests {
    private HostJarTests() {
    }

    public static void testFirstStartCreatesBetaFilesWithoutReplacingOperatorSettings() throws IOException {
        Path dir = Files.createTempDirectory("host defaults");
        HostStarter.settings(dir);
        Path properties = dir.resolve("server.properties");
        check(Files.readAllLines(properties).contains("server-ip=127.0.0.1"), "new host must start locally");
        byte[] custom = ArchiveWriter.utf8("server-ip=\nserver-port=25570\n");
        Files.write(properties, custom);
        for (String file : Arrays.asList("ops.txt", "white-list.txt", "banned-players.txt", "banned-ips.txt")) {
            Path list = dir.resolve(file);
            check(Files.size(list) == 0, file);
            Files.write(list, ArchiveWriter.utf8("guest\n"));
            HostStarter.settings(dir);
            check(Files.readAllLines(list).equals(Arrays.asList("guest")), file);
        }
        check(Arrays.equals(custom, Files.readAllBytes(properties)), "operator network settings changed");
    }

    public static void testAHostFolderOfAnotherBuildIsLeftAlone() throws IOException {
        Path root = Files.createTempDirectory("host jar");
        List<String> list = Arrays.asList("Pack 1");
        HostStarter.unpack(root, list);
        check(Files.exists(root.resolve(HostStarter.BUILD)), "no note of the build");
        HostStarter.unpack(root, list); // the same build again: nothing to do
        refused(root, Arrays.asList("Pack 2"), "another build");
        Path own = Files.createTempDirectory("own files");
        Files.write(own.resolve("level.dat"), new byte[0]);
        refused(own, list, "files of its own");
        refused(Files.createTempDirectory("outside"), Arrays.asList("Pack 1", "../over.txt"), "outside its folder");
    }

    public static void testAnEndedUnpackingIsBegunAgain() throws IOException {
        Path root = Files.createTempDirectory("half");
        refused(root, Arrays.asList("Pack 1", "mods/missing.jar"), "not whole");
        HostStarter.unpack(root, Arrays.asList("Pack 1"));
        check(Files.exists(root.resolve(HostStarter.BUILD)), "the second try did not end it");
    }

    public static void testAHostJarCarriesItsPackAndNoGame() throws IOException {
        Path root = Files.createTempDirectory("pack");
        Path game = Files.createDirectories(root.resolve("game/mods"));
        Files.write(game.resolve("a mod.zip"), new byte[] {1});
        for (String name : new String[] {"build/deps.properties", "src/tools/installer/NOTICES", "LICENSE"}) {
            Files.createDirectories(root.resolve(name).getParent());
            Files.copy(java.nio.file.Paths.get(name), root.resolve(name));
        }
        for (String name : new String[] {"launch", "nullgl", "b1.7.3-client"}) { // the build makes the real ones later
            ArchiveWriter.writeJar(root.resolve("target/loader/dist/lazuria-loader-" + name + "-0.1.0.jar"),
                    java.util.Collections.singletonMap("a.txt", new byte[0]), null);
        }
        DepsManifest deps = DepsManifest.load(root);
        Files.createDirectories(root.resolve("only/mods"));
        Files.write(root.resolve("only/mods/host.zip"), new byte[] {2});
        Path jar = HostPackager.write(deps, root.resolve("out/server.jar"),
                new PackInstance(root.resolve("game"), null, "A pack"), Files.createDirectories(root.resolve("only/mods")).getParent());
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            check(zip.getEntry("lazuria/tools/installer/HostStarter$Profile.class") != null, "missing profile interface");
            check(zip.getEntry(HostStarter.PACK + "mods/a mod.zip") != null, "the pack is missing");
            check(zip.getEntry("lazuria-installer/jars/lazuria-loader-nullgl-0.1.0.jar") != null, "no null GL");
            check(zip.stream().noneMatch(e -> e.getName().startsWith("net/minecraft")
                    || e.getName().contains("minecraft-b1.7.3")), "the game is in it");
            String list = new String(ArchiveWriter.readAll(zip.getInputStream(zip.getEntry(HostStarter.LIST))), "UTF-8");
            check(list.matches("A pack [0-9a-f]{12}\nmods/a mod.zip\nmods/host.zip\n"), list);
        }
    }

    public static void testAPacksOwnJavaOptionsReachItsPlayers() throws IOException {
        PackInstance pack = new PackInstance(Files.createTempDirectory("args"), null, "A pack", "-javaagent:agent/ears.jar", 8);
        check(pack.majors().equals("8, 21"), pack.majors());
        check(!pack.instanceCfg().contains("--add-opens java"), "Java 8 takes what follows the space for the game's class");
        check(pack.instanceCfg().contains("-Duser.country=US -javaagent:agent/ears.jar\n"), pack.instanceCfg());
    }

    public static void testTheJavaOfAHostIsReadFromItsVersion() throws IOException {
        check(HostJava.major("1.8.0_402") == 8 && HostJava.major("21.0.13") == 21 && HostJava.major("22-ea") == 22,
                "versions misread");
        check(HostJava.javaUnder(Files.createTempDirectory("no java"), 8) == null, "found a Java in an empty folder");
        check("server".equals(HostStarter.folderName("server.jar")), "folder name");
    }

    private static void refused(Path dir, List<String> list, String why) {
        try {
            HostStarter.unpack(dir, list);
            throw new AssertionError("unpacked into " + dir);
        } catch (IOException expected) {
            check(expected.getMessage().contains(why), expected.getMessage());
        }
    }
}
