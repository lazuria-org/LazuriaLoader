package lazuria.launch;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public final class ArchiveCheckTests {
    private ArchiveCheckTests() {
    }

    public static void testBadDownloadsAreNamedBeforeDiscovery() throws Exception {
        Path game = Files.createTempDirectory("downloads");
        Path mods = Files.createDirectories(game.resolve("mods"));
        Files.write(mods.resolve("bad.jar"), bytes("download failed"));
        Files.write(mods.resolve("notes.zip"), zip("readme.txt", bytes("read me")));
        Files.write(mods.resolve("wrong.jar"), zip("META-INF/mods.toml", bytes("modLoader")));
        byte[] mod = zip("mod_Gear.class", bytes("Version"));
        Files.write(mods.resolve("outer.zip"), zip("folder/gear.jar", mod));
        Files.write(mods.resolve("one.jar"), mod);
        Files.write(mods.resolve("two.zip"), mod);
        Files.write(game.resolve(JarMods.LIST), bytes("missing.jar\n"));
        String report = Resolve.plan(game, false).report("test");
        for (String line : new String[] {"broken mods/bad.jar", "empty mods/notes.zip", "version mods/wrong.jar",
                "wrapped mods/outer.zip", "duplicate mods/two.zip", "list missing.jar"}) {
            check(report.contains("refused mods." + line), report);
        }
        check(report.contains("folder/gear.jar") && report.contains("mods/one.jar"), report);
        check(!Files.exists(game.resolve(Resolve.REPORT)), "planning wrote a file");
        try {
            Launch.prepare(game, false);
            throw new AssertionError("the launch ran past a bad download");
        } catch (IllegalStateException stopped) {
            check(stopped.getMessage().contains("Replace it"), stopped.toString());
            check(Files.isRegularFile(game.resolve(Resolve.REPORT)), "launch report missing");
        }
    }

    public static void testKeepResourcesAndFabricModules() throws Exception {
        Path game = Files.createTempDirectory("archives");
        Path mods = Files.createDirectories(game.resolve("mods"));
        Files.write(mods.resolve("config.txt"), bytes("plain file"));
        Files.write(mods.resolve("textures.zip"), zip("gui/icons.png", bytes("pixels")));
        Files.write(mods.resolve("library.jar"), zip("fabric.mod.json", bytes("{\"id\":\"library\"}"),
                "META-INF/jars/bundled.jar", zip("fabric.mod.json", bytes("{\"id\":\"bundled\"}"))));
        String report = Resolve.plan(game, false).report("test");
        check(report.endsWith("0 unresolved\n") && !report.contains("config.txt"), report);
    }

    public static void testTruncatedClassAttributeStopsAtTheEndOfTheFile() throws IOException {
        org.objectweb.asm.ClassWriter writer = new org.objectweb.asm.ClassWriter(0);
        writer.visit(52, 1, "A", null, "java/lang/Object", null);
        writer.visitField(25, "x", "I", null, 1).visitEnd();
        byte[] file = writer.toByteArray();
        try {
            ClassNames.read(java.util.Arrays.copyOf(file, file.length - 5));
            throw new AssertionError("a truncated field was read");
        } catch (java.io.EOFException stopped) {
            check(stopped.getMessage().contains("attribute"), stopped.toString());
        }
    }

    public static void testClassicClientNeedsItsModLoaderButTheServerHasOne() throws IOException {
        Path game = Files.createTempDirectory("classic");
        Path mods = Files.createDirectories(game.resolve("mods"));
        Files.write(mods.resolve("wheel.jar"), zip("mod_Wheel.class", ModEntryTests.entry("mod_Wheel", false)));
        String report = Resolve.plan(game, false).report("f");
        check(report.contains("refused mods.missing mods/wheel.jar: Install ModLoader"), report);
        check(Resolve.plan(game, true).refusals.isEmpty(), "the server supplies ModLoader");
        loader(game);
        check(Resolve.plan(game, false).refusals.isEmpty(), "a client with its own ModLoader");
    }

    static void loader(Path game) throws IOException {
        Files.write(game.resolve("loader.zip"), zip("ModLoader.class", new byte[0], "BaseMod.class", new byte[0]));
        Files.write(game.resolve(JarMods.LIST), bytes("loader.zip\n"));
    }

    public static void testFabricRequiresAnotherGameOrAnotherMod() throws IOException {
        Path game = Files.createTempDirectory("needs");
        Path mods = Files.createDirectories(game.resolve("mods"));
        String metadata = "{\"id\":\"wheel\",\"depends\":{\"minecraft\":\"1.20.1\",\"axle\":\"*\"}}";
        Path wheel = mods.resolve("wheel.jar");
        Files.write(wheel, zip("fabric.mod.json", bytes(metadata)));
        String report = Resolve.plan(game, false).report("f");
        check(report.contains("mods.version mods/wheel.jar") && report.contains("requires axle"), report);
        Files.write(wheel, zip("fabric.mod.json", bytes(metadata.replace("1.20.1", "b1.7.3"))));
        Files.write(mods.resolve("base.jar"), zip("fabric.mod.json", bytes("{\"id\":\"base\",\"provides\":[\"axle\"]}")));
        Resolve fixed = Resolve.plan(game, false);
        check(fixed.warnings.isEmpty() && fixed.refusals.isEmpty(), fixed.report("f"));
    }

    public static void testFabricFileNamesTheBrokenDescriptor() throws Exception {
        Path game = Files.createTempDirectory("descriptor");
        Path archive = Files.createDirectories(game.resolve("mods")).resolve("wheels.jar");
        for (String bad : new String[] {"{}", "not json", "{\"id\":\"", "{\"id\":\"wheel\"", "{\"id\":\"wheel\",\""}) {
            Files.write(archive, zip("fabric.mod.json", bytes(bad)));
            String report = Resolve.plan(game, false).report("f");
            check(report.contains("refused mods.broken mods/wheels.jar") && report.contains("fabric.mod.json"), report);
            try {
                Launch.prepare(game, false);
                throw new AssertionError("started a broken mod");
            } catch (IllegalStateException stopped) {
                check(stopped.getMessage().contains("Replace the archive"), stopped.toString());
            }
        }
        Files.write(archive, zip("fabric.mod.json", bytes("{\"name\":\"\\\"Wheel\\\"\",\"id\":\"wheel\"}")));
        check(Resolve.plan(game, false).refusals.isEmpty(), "escaped quotes in a name");
    }

    public static void testAWindowsListAndModsHaveOneNameForTheSameFile() throws IOException {
        Path game = Files.createTempDirectory("listed");
        Path archive = Files.createDirectories(game.resolve("mods")).resolve("gear.zip");
        Files.write(archive, zip("mod_Gear.class", ModEntryTests.entry("mod_Gear", false),
                "BaseMod.class", new byte[0], "ModLoader.class", new byte[0]));
        Path list = game.resolve(JarMods.LIST);
        Files.write(list, bytes("\uFEFF# Gear\r\n.\\mods\\gear.zip\r\n"));
        Resolve plan = Resolve.plan(game, false);
        check(plan.refusals.isEmpty() && plan.ecosystems.get("classic").equals(java.util.Arrays.asList("mods/gear.zip")),
                plan.report("f"));
        check("Gear".equals(plan.names.get("mods/gear.zip")), plan.names.toString());
        Files.write(list, bytes("mods\\gear.zip\nmods/gear.zip\n"));
        check(Resolve.plan(game, false).report("f").contains("twice in jarmods.list"), "two paths to one file");
    }

    static byte[] zip(Object... entries) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream out = new ZipOutputStream(bytes)) {
            for (int i = 0; i < entries.length; i += 2) {
                out.putNextEntry(new ZipEntry((String) entries[i]));
                out.write((byte[]) entries[i + 1]);
                out.closeEntry();
            }
        }
        return bytes.toByteArray();
    }

    static byte[] bytes(String text) {
        return text.getBytes(java.nio.charset.StandardCharsets.UTF_8);
    }

    static void check(boolean ok, String message) {
        if (!ok) {
            throw new AssertionError(message);
        }
    }
}
