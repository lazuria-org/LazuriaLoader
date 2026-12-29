package lazuria.tests;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import lazuria.launch.JarMods;
import lazuria.launch.Resolve;

/** Jar-mods the player put in {@code mods/} go into the game in an order their files show (docs/resolver/jar-mods.md). */
public final class JarModOrderTests {
    private JarModOrderTests() {
    }

    /** The loaders first, whatever their files are called, then what is made over them; a plain mod stays a mod. */
    public static void testTheLoadersGoUnderTheMods() throws Exception {
        Path game = folder();
        zip(game, "a-mod.zip", "aa", type("Object", "game", "forge/ForgeHooks", "Sword"), "mod_Sword", type("BaseMod", "Sword"));
        zip(game, "forge.zip", "forge/ForgeHooks", type("Object"), "forge/MinecraftForge", type("Object"), "ModLoader", type("Object", "forge"));
        zip(game, "modloader.zip", "ModLoader", type("Object", "risugami"), "BaseMod", type("Object"), "aa", type("Object", "game", "ModLoader"));
        zip(game, "plain.zip", "mod_Plain", type("BaseMod"));
        expect(game, "mods/modloader.zip", "mods/forge.zip", "mods/a-mod.zip");
        String report = Resolve.plan(game, false).report("f");
        check(report.endsWith("0 unresolved\n"), report);
    }

    /** A copy that holds what another added, and more, was made over it. */
    public static void testACopyThatHoldsTheOthersGoesOverIt() throws Exception {
        Path game = folder();
        zip(game, "a.zip", "aa", type("Object", "game", "first", "second"));
        zip(game, "b.zip", "aa", type("Object", "game", "first"));
        expect(game, "mods/b.zip", "mods/a.zip");
        String report = Resolve.plan(game, false).report("f");
        check(report.contains("conflict mods.jar-mod-order mods/b.zip mods/a.zip: both change aa -> mods/a.zip goes over"
                + " it: it holds what the other adds to aa, and more\n"), report);
    }

    /** A copy with a field another of its mod's classes uses goes over one without it: the other order stops the game. */
    public static void testACopyOtherClassesNeedGoesOver() throws Exception {
        Path game = folder();
        org.objectweb.asm.ClassWriter living = new org.objectweb.asm.ClassWriter(0);
        living.visit(49, 1, "aa", null, "java/lang/Object", null);
        living.visitField(1, "sickness", "I", null, null);
        org.objectweb.asm.ClassWriter drawing = new org.objectweb.asm.ClassWriter(0);
        drawing.visit(49, 1, "Drawing", null, "java/lang/Object", null);
        org.objectweb.asm.MethodVisitor code = drawing.visitMethod(9, "draw", "(Laa;)I", null, null);
        code.visitVarInsn(25, 0);
        code.visitFieldInsn(180, "aa", "sickness", "I");
        code.visitInsn(172);
        code.visitMaxs(1, 1);
        zip(game, "a.zip", "aa", living.toByteArray(), "Drawing", drawing.toByteArray());
        zip(game, "b-patch.zip", "aa", type("java/lang/Object", "game", "second"));
        zip(game, "../game.jar", "aa", type("java/lang/Object", "game"));
        expect(game, "mods/b-patch.zip", "mods/a.zip");
        check(Resolve.plan(game, false).report("f").endsWith("0 unresolved\n"), "a question whose one answer stops the game");
    }

    /** Two unrelated changes to one class are a question, with a line for each answer; the answer is followed. */
    public static void testTwoUnrelatedChangesAreAsked() throws Exception {
        Path game = folder();
        zip(game, "a.zip", "aa", type("Object", "game", "first"));
        zip(game, "b.zip", "aa", type("Object", "game", "second"));
        Resolve plan = Resolve.plan(game, false);
        String report = plan.report("f");
        check(report.contains("fix mods.jar-mod-order mods/a.zip mods/b.zip: [mods.over] \"b.zip\" = \"a.zip\"\n")
                && report.contains("fix mods.jar-mod-order mods/a.zip mods/b.zip: [mods.over] \"a.zip\" = \"b.zip\"\n"), report);
        try {
            plan.refuseIds();
            throw new AssertionError("a question started the game");
        } catch (IllegalStateException refused) {
            check(refused.getMessage().contains("both change aa"), refused.getMessage());
        }
        Files.write(game.resolve("lazuria.toml"), "[mods.over]\n\"a.zip\" = \"b.zip\"\n".getBytes(StandardCharsets.UTF_8));
        expect(game, "mods/b.zip", "mods/a.zip");
        check(Resolve.plan(game, false).report("f").endsWith("0 unresolved\n"), "the answer is not followed");
    }

    /** A patch named so, with classes of its mod alone, goes over the mod though it takes something out. */
    public static void testAPatchGoesOverItsMod() throws Exception {
        Path game = folder();
        zip(game, "a-menu-patch.zip", "Menu", type("Object", "one"));
        zip(game, "menu.zip", "Menu", type("Object", "one", "two"), "mod_Menu", type("BaseMod", "Menu"));
        expect(game, "mods/menu.zip", "mods/a-menu-patch.zip");
    }

    /** A 1.2.5 mod is no jar-mod wherever its mod class is, and whatever the first one in its archive looks like. */
    public static void testA125ModIsNoJarMod() throws Exception {
        Path game = folder();
        zip(game, "forestry.jar", "forestry/Plugin", type("Object"), "forestry/mod_Forestry", lazuria.launch.ModEntryTests.entry("forestry/mod_Forestry", true));
        zip(game, "buildcraft.zip", "mod_Core$Index", type("Object"), "mod_Core", lazuria.launch.ModEntryTests.entry("mod_Core", true), "api/Pipe", type("Object", "one"));
        zip(game, "pipes.zip", "mod_Pipes", lazuria.launch.ModEntryTests.entry("mod_Pipes", true), "api/Pipe", type("Object", "two"));
        expect(game);
        String report = Resolve.plan(game, false).report("f");
        check(report.contains("ecosystem bridge-1.2.5 mods/buildcraft.zip mods/forestry.jar mods/pipes.zip\n")
                && !report.contains("ecosystem classic"), report);
    }

    /** With an order written down nothing is looked for, and a mod of another game version is no jar-mod. */
    public static void testAWrittenOrderAndAnotherVersionAreLeftAlone() throws Exception {
        Path game = folder();
        zip(game, "later.zip", "aa", type("Other", "first"));
        expect(game);
        zip(game, "a.zip", "aa", type("Object", "game", "first"));
        expect(game, "mods/a.zip");
        Files.write(game.resolve(JarMods.LIST), "# mine\n".getBytes(StandardCharsets.UTF_8));
        expect(game);
    }

    public static void testInstalledServerFindsItsJarMods() throws IOException {
        java.util.Properties before = System.getProperties();
        System.setProperties((java.util.Properties) before.clone());
        try {
            Path game = folder();
            zip(game, "stairs.zip", "aa", type("Object", "game", "stairs"));
            System.clearProperty("lazuria.game.jar");
            System.setProperty("fabric.gameJarPath", game.resolve("game.jar").toString());
            Resolve.plan(game, true);
            check(JarMods.of(game).equals(Arrays.asList("mods/stairs.zip")), JarMods.of(game).toString());

            System.setProperty("lazuria.game.jar", game.resolve("game.jar").toString());
            System.setProperty("fabric.gameJarPath", game.resolve("missing.jar").toString());
            expect(game, "mods/stairs.zip");
        } finally {
            System.setProperties(before);
        }
    }

    private static void expect(Path game, String... order) throws IOException {
        Resolve.plan(game, false);
        check(JarMods.of(game).equals(Arrays.asList(order)), JarMods.of(game).toString());
    }

    /** A game folder, with a game of one class. */
    private static Path folder() throws IOException {
        Path game = Files.createTempDirectory("jarmods");
        Files.createDirectories(game.resolve("mods"));
        zip(game, "../game.jar", "aa", type("Object", "game"));
        System.setProperty("lazuria.game.jar", game.resolve("game.jar").toString());
        return game;
    }

    private static void zip(Path game, String file, Object... entries) throws IOException {
        try (OutputStream out = Files.newOutputStream(game.resolve("mods").resolve(file)); ZipOutputStream zip = new ZipOutputStream(out)) {
            for (int i = 0; i < entries.length; i += 2) {
                zip.putNextEntry(new ZipEntry(entries[i] + ".class"));
                zip.write((byte[]) entries[i + 1]);
                zip.closeEntry();
            }
        }
    }

    /** A class file that extends a class and names others. */
    private static byte[] type(String parent, String... names) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        out.writeInt(0xCAFEBABE);
        out.writeInt(49);
        out.writeShort(3 + 2 * names.length);
        constant(out, 1, parent);
        for (int i = 0; i < names.length; i++) {
            constant(out, 3 + 2 * i, names[i]);
        }
        out.writeShort(0);
        out.writeShort(0);
        out.writeShort(2);
        for (int i = 0; i < 4; i++) {
            out.writeShort(0); // no interface, field, method or attribute
        }
        return bytes.toByteArray();
    }

    private static void constant(DataOutputStream out, int at, String name) throws IOException {
        out.writeByte(1);
        out.writeUTF(name);
        out.writeByte(7);
        out.writeShort(at);
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
