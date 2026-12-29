package lazuria.mods.stationapi.bridge;

import static lazuria.mods.stationapi.bridge.Fixtures.check;
import static lazuria.mods.stationapi.bridge.Fixtures.equal;
import static lazuria.mods.stationapi.bridge.Fixtures.refused;
import static lazuria.mods.stationapi.bridge.Fixtures.utf8;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The launcher's StationAPI step: it changes nothing without a Babric archive, bridges one into the
 * folder Fabric reads, keeps an unchanged output (an older bridge's is redone), and fails closed without the Babric mappings or the
 * Babric platform's libraries. With the real archives in {@code $LAZURIA_STATIONAPI} (else
 * {@code local/stationapi}), it remaps StationAPI itself and checks that no Babric name is left.
 */
public final class StepTests {
    private StepTests() {
    }

    /** A class loader that finds each library the step asks for. */
    private static final ClassLoader LIBRARIES = new ClassLoader(null) {
        @Override
        protected URL findResource(String name) {
            return StepTests.class.getResource("StepTests.class");
        }
    };

    public static void testNoBabricArchiveChangesNothing() throws Exception {
        Path game = Files.createTempDirectory("stationapi-game");
        Files.createDirectories(game.resolve("mods"));
        write(game.resolve("mods/native.jar"), fabricMod("native", "package mod; public class Native {"
                + " String s = \"net/minecraft/unmapped/C_1\"; }"));
        clearProperties();
        List<ModsBridge.Entry> entries = BridgeStep.run(game, mods(game), new ClassLoader(null) { }, Fixtures::calamusFile);
        check(entries.isEmpty(), "nothing bridged");
        check(System.getProperty("fabric.modsFolder") == null, "Fabric keeps its mods folder");
        check(!Files.exists(game.resolve(".lazuria")), "nothing written");
    }

    public static void testFabricDoesNotFindTheBlockedCopyWithoutBabric() throws Exception {
        Path game = Files.createTempDirectory("copies");
        Path kept = game.resolve("mods/new.jar");
        Path old = game.resolve("mods/old.jar");
        Files.createDirectories(kept.getParent());
        write(kept, fabricMod("bench", "package mod; public class Bench { }"));
        write(old, Files.readAllBytes(kept));
        clearProperties();
        String key = lazuria.launch.ResolveMods.BLOCKED;
        String before = System.setProperty(key, old.toAbsolutePath().toString());
        try {
            BridgeStep.run(game, java.util.Collections.singletonList(kept), new ClassLoader(null) { },
                    () -> { throw new AssertionError("nothing to remap"); });
            Path folder = java.nio.file.Paths.get(System.getProperty("fabric.modsFolder"));
            equal(Files.readAllBytes(kept), Files.readAllBytes(folder.resolve("new.jar")));
            check(!Files.exists(folder.resolve("old.jar")) && Files.exists(old), "only the filtered copy changes");
        } finally {
            clearProperties();
            if (before == null) {
                System.clearProperty(key);
            } else {
                System.setProperty(key, before);
            }
        }
    }

    public static void testBabricArchiveIsBridgedForFabric() throws Exception {
        Path game = Files.createTempDirectory("stationapi-game");
        Files.createDirectories(game.resolve("mods"));
        Files.write(game.resolve("intermediary-upstream-b1.7.3-v2.jar"), Fixtures.babricJar());
        write(game.resolve("mods/babric.jar"), fabricMod("babric", Fixtures.BABRIC_STUB, RemapTests.MOD));
        write(game.resolve("mods/native.jar"), fabricMod("native", "package mod; public class Native { }"));
        Files.write(game.resolve("mods/classic.zip"), utf8("not a Fabric mod"));
        clearProperties();
        try {
            List<ModsBridge.Entry> first = BridgeStep.run(game, mods(game), LIBRARIES, Fixtures::calamusFile);
            Path out = game.resolve(".lazuria/stationapi/mods");
            equal(out.toString(), System.getProperty("fabric.modsFolder"));
            equal(out.resolve("bridge.report").toString(), System.getProperty(BridgeStep.REPORT));
            equal("babric.jar bridged", first.get(0).file + " " + first.get(0).action);
            equal("native.jar as-is", first.get(1).file + " " + first.get(1).action);
            equal(2, first.size());
            byte[] bridged = Files.readAllBytes(out.resolve("babric.jar"));
            check(!BridgeStep.namesBabric(bridged), "the bridged archive names no Babric class");
            equal(Files.readAllBytes(game.resolve("mods/native.jar")), Files.readAllBytes(out.resolve("native.jar")));
            clearProperties();
            List<ModsBridge.Entry> again = BridgeStep.run(game, mods(game), LIBRARIES, Fixtures::calamusFile);
            equal("kept", again.get(0).action);
            equal(first.get(0).outputSha256, again.get(0).outputSha256);
            Path report = out.resolve("bridge.report");
            String older = new String(Files.readAllBytes(report), StandardCharsets.UTF_8).replace(" remap-2 ", " ");
            Files.write(report, utf8(older));
            clearProperties();
            List<ModsBridge.Entry> upgraded = BridgeStep.run(game, mods(game), LIBRARIES, Fixtures::calamusFile);
            equal("bridged", upgraded.get(0).action);
        } finally {
            clearProperties();
        }
    }

    public static void testMissingLibrariesOrMappingsFailClosed() throws Exception {
        Path game = Files.createTempDirectory("stationapi-game");
        Files.createDirectories(game.resolve("mods"));
        write(game.resolve("mods/babric.jar"), fabricMod("babric", Fixtures.BABRIC_STUB, RemapTests.MOD));
        clearProperties();
        String libraries = refused(() -> run(game, new ClassLoader(null) { }));
        check(libraries.contains("com.google.guava:guava:31.0.1-jre")
                && libraries.contains("org.apache.logging.log4j:log4j-api:2.16.0"), libraries);
        check(refused(() -> run(game, LIBRARIES)).contains("intermediary-upstream-b1.7.3-v2.jar"), "mappings");
        Files.write(game.resolve("jarmods.list"), utf8("# ModLoader B1.7.3\njarmods/modloader.zip\n"));
        if (!BridgeStep.netOpen()) {
            check(refused(() -> run(game, LIBRARIES)).contains("--add-opens java.base/java.net=ALL-UNNAMED"), "opens");
        }
        check(System.getProperty("fabric.modsFolder") == null, "Fabric keeps its mods folder");
    }

    /** StationAPI and its mods from their official releases, when present locally (never committed). */
    public static void testRealStationApiArchivesLeaveNoBabricName() throws Exception {
        String dir = System.getenv("LAZURIA_STATIONAPI");
        Path local = Paths.get(dir != null ? dir : "local/stationapi");
        Path calamusJar = Paths.get(lazuria.tests.RunTests.inputs[4]);
        List<Path> archives = new ArrayList<>();
        Path babricJar = null;
        if (Files.isDirectory(local)) {
            try (DirectoryStream<Path> listing = Files.newDirectoryStream(local, "*.jar")) {
                for (Path p : listing) {
                    if (p.getFileName().toString().startsWith("intermediary-upstream-")) {
                        babricJar = p;
                    } else {
                        archives.add(p);
                    }
                }
            }
        }
        if (babricJar == null || archives.isEmpty()) {
            System.out.println("stationapi: no local StationAPI archives in " + local + "; real-archive check skipped");
            return;
        }
        TinyFile calamus = TinyFile.fromJar(calamusJar);
        java.util.Set<String> known = new java.util.HashSet<>();
        for (TinyFile.Type type : calamus.types) {
            known.add(type.name(calamus.column("intermediary")));
        }
        ArchiveRemapper remapper = new ArchiveRemapper(BridgeMappings.join(TinyFile.fromJar(babricJar), calamus));
        archives.sort(null);
        for (Path archive : archives) {
            byte[] out = remapper.remap(Files.readAllBytes(archive), archive.getFileName().toString()).bytes;
            check(!BridgeStep.namesBabric(out), archive.getFileName() + " still names a Babric class");
            checkCalamusNames(out, known, archive.getFileName().toString());
        }
        System.out.println("stationapi: " + archives.size() + " local archives bridged with no Babric name left");
    }

    /** Each Calamus class a bridged archive names exists in the Calamus mappings. */
    private static void checkCalamusNames(byte[] archive, java.util.Set<String> known, String name) throws IOException {
        Pattern token = Pattern.compile("net/minecraft/unmapped/C_[0-9]+");
        for (Map.Entry<String, byte[]> entry : ArchiveTests.unzip(archive).entrySet()) {
            if (entry.getKey().endsWith(".jar")) {
                checkCalamusNames(entry.getValue(), known, name + "!" + entry.getKey());
                continue;
            }
            Matcher m = token.matcher(new String(entry.getValue(), StandardCharsets.ISO_8859_1));
            while (m.find()) {
                check(known.contains(m.group()), name + "!" + entry.getKey() + " names unknown " + m.group());
            }
        }
    }

    private static void run(Path game, ClassLoader libraries) {
        try {
            BridgeStep.run(game, mods(game), libraries, Fixtures::calamusFile);
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    private static List<Path> mods(Path game) throws IOException {
        List<Path> out = new ArrayList<>();
        try (DirectoryStream<Path> listing = Files.newDirectoryStream(game.resolve("mods"), "*.{jar,zip}")) {
            for (Path p : listing) {
                out.add(p);
            }
        }
        out.sort(null);
        return out;
    }

    /** A Fabric mod archive with the given classes compiled in; the first source may be a stub it leaves out. */
    private static byte[] fabricMod(String id, String... sources) throws IOException {
        Path classes = Fixtures.compile(sources);
        Map<String, byte[]> entries = new TreeMap<>();
        entries.put("fabric.mod.json", utf8("{\"schemaVersion\":1,\"id\":\"" + id + "\"}"));
        try (java.util.stream.Stream<Path> walk = Files.walk(classes)) {
            for (Path p : (Iterable<Path>) walk.filter(f -> f.toString().endsWith(".class"))::iterator) {
                String entry = classes.relativize(p).toString().replace('\\', '/');
                if (entry.startsWith("mod/")) {
                    entries.put(entry, Files.readAllBytes(p));
                }
            }
        }
        return Fixtures.zip(entries);
    }

    private static void write(Path file, byte[] bytes) throws IOException {
        Files.write(file, bytes);
    }

    private static void clearProperties() {
        System.clearProperty("fabric.modsFolder");
        System.clearProperty(BridgeStep.REPORT);
    }
}
