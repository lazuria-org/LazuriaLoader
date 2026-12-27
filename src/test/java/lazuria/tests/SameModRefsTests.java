package lazuria.tests;

import static lazuria.tests.SameModTests.check;
import static lazuria.tests.SameModTests.prefer;
import static lazuria.tests.SameModTests.zip;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.GZIPOutputStream;
import lazuria.launch.Resolve;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * The archives that need a blocked copy's classes leave with it (docs/resolver/same-mod.md, "The same mod"): a classic
 * mod whose start reads classic IC2's {@code mod_IC2} out of any guard leaves when IC2 1.2.5 is chosen, one that
 * reads it only under {@code isModLoaded("mod_IC2")} stays, and a world holding the leaving mod's content refuses the
 * choice.
 */
public final class SameModRefsTests {
    private SameModRefsTests() {
    }

    /** A hard reference leaves with the copy, a guarded one stays; the choice names what leaves. */
    public static void testAModThatReadsABlockedCopyLeavesWithIt() throws Exception {
        Path game = pack();
        String report = Resolve.plan(game, false).report("f");
        check(report.contains("[mods.prefer] ic2 = \"1.2.5\" runs mods/ic2-125.zip (bridge-1.2.5, mod class mod_IC2),"
                + " leaves out ic2.zip and with it ee.zip;"), report);
        prefer(game, "ic2 = \"1.2.5\"");
        report = Resolve.plan(game, false).report("f");
        check(report.contains("conflict mods.same-mod mod_EE: references mod_IC2 of ic2 from mod_EE, which is not"
                + " loaded -> not loaded: ee.zip"), report);
        check(report.contains("evidence mods.same-mod mod_Chest: chests.zip references mod_IC2 only by its name; mod_IC2"
                + " only under a check that mod_IC2 is there of ic2: kept") && !report.contains("not loaded: chests.zip"), report);
        check(report.endsWith("0 unresolved\n"), report);
        prefer(game, "ic2 = \"classic\"");
        report = Resolve.plan(game, false).report("f");
        check(!report.contains("mod_EE") && report.endsWith("0 unresolved\n"), report);
    }

    /** A world holding content of a mod that leaves with the copy refuses the choice, naming the line that keeps it. */
    public static void testAWorldHoldingTheLeavingModRefusesTheChoice() throws Exception {
        Path game = pack();
        Path world = Files.createDirectories(game.resolve("saves/world/players"));
        gzip(game.resolve("saves/world/level.dat"), "\u0001\u0000\u0004Size\u0001");
        gzip(world.resolve("a.dat"), "\u0008\u0000\u0002id\u0000\u0009Collector");
        prefer(game, "ic2 = \"1.2.5\"");
        String report = Resolve.plan(game, false).report("f");
        check(report.contains("refused mods.same-mod-world mod_EE: saves/world holds mod_EE's content (id Collector),"
                + " which leaves with ic2's classic copy (settled by [mods.prefer]); keep it with [mods.prefer] ic2 ="
                + " \"classic\""), report);
        check(report.contains("fix mods.same-mod-world mod_EE: [mods.prefer] ic2 = \"classic\""), report);
    }

    /**
     * A kept jar-mod's stub of a blocked copy's class (Moon Mod's {@code AetherItems}, which the Aether's own copy
     * listed after it replaced in the pack alone) does not stand for it: a mod reading the class leaves with the copy.
     */
    public static void testAStubTheBlockedCopyReplacedDoesNotKeepItsReaders() throws Exception {
        Path game = Files.createTempDirectory("samemodstub");
        zips(game.resolve("stub.zip"), "mod_Moon", holder("mod_Moon", false), "IC2Items", holder("IC2Items", false));
        zips(game.resolve("ic2.zip"), "mod_IC2", holder("mod_IC2", true), "IC2Items", holder("IC2Items", true));
        zips(game.resolve("tools.zip"), "mod_Tools", reader("mod_Tools", "IC2Items"));
        Files.write(game.resolve("jarmods.list"), "stub.zip\nic2.zip\ntools.zip\n".getBytes(StandardCharsets.UTF_8));
        Files.createDirectories(game.resolve("mods"));
        zip(game.resolve("mods/ic2-125.zip"), "mod_IC2.class", "getVersion load");
        prefer(game, "ic2 = \"1.2.5\"");
        String report = Resolve.plan(game, false).report("f");
        check(report.contains("conflict mods.same-mod mod_Tools: references IC2Items of ic2 from mod_Tools, which is not"
                + " loaded -> not loaded: tools.zip"), report);
        check(!report.contains("not loaded: stub.zip") && report.endsWith("0 unresolved\n"), report);
    }

    /** A mod that asks IC2's API as it starts leaves with IC2, though another mod carries that API; that one stays. */
    public static void testAModThatBorrowsAnothersCopyOfAnApiLeaves() throws Exception {
        Path game = Files.createTempDirectory("samemodborrowed");
        zip(game.resolve("ic2.zip"), "mod_IC2.class", type("mod_IC2", null, false));
        Files.write(game.resolve("jarmods.list"), "ic2.zip\n".getBytes(StandardCharsets.UTF_8));
        Files.createDirectories(game.resolve("mods"));
        byte[] api = holder("ic2/api/Items", true);
        zips(game.resolve("mods/ic2-125.zip"), "mod_IC2", mod125("mod_IC2", null), "ic2/api/Items", api,
                "ic2/common/Machine", holder("ic2/common/Machine", true));
        zips(game.resolve("mods/carts.zip"), "mod_Carts", mod125("mod_Carts", "ic2/api/Items"), "ic2/api/Items", api);
        zips(game.resolve("mods/suit.zip"), "mod_Suit", mod125("mod_Suit", "ic2/api/Items"));
        prefer(game, "ic2 = \"classic\"");
        String report = Resolve.plan(game, false).report("f");
        check(report.contains("conflict mods.same-mod mod_Suit: references ic2.api.Items of ic2 from mod_Suit, which is"
                + " not loaded -> not loaded: mods/suit.zip"), report);
        check(!report.contains("not loaded: mods/carts.zip") && report.endsWith("0 unresolved\n"), report);
        prefer(game, "ic2 = \"1.2.5\"");
        report = Resolve.plan(game, false).report("f");
        check(!report.contains("mods/suit.zip, ") && !report.contains("not loaded: mods/suit.zip"), report);
    }

    /** A 1.2.5 mod class, whose static start reads {@code asked.ore} unless it is null. */
    private static byte[] mod125(String name, String asked) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS);
        new org.objectweb.asm.ClassReader(asked == null ? holder(name, true) : reader(name, asked)).accept(writer, 0);
        for (String[] method : new String[][] {{"getVersion", "()Ljava/lang/String;"}, {"load", "()V"}}) {
            writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT, method[0], method[1], null, null).visitEnd();
        }
        return writer.toByteArray();
    }

    /** A class with a static field {@code ore}, or none. */
    private static byte[] holder(String name, boolean field) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC, name, null, "java/lang/Object", null);
        if (field) {
            writer.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "ore", "I", null, null).visitEnd();
        }
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** A mod class whose static start reads {@code owner.ore}. */
    private static byte[] reader(String name, String owner) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC, name, null, "java/lang/Object", null);
        MethodVisitor start = writer.visitMethod(Opcodes.ACC_STATIC, "<clinit>", "()V", null, null);
        start.visitCode();
        start.visitFieldInsn(Opcodes.GETSTATIC, owner, "ore", "I");
        start.visitInsn(Opcodes.POP);
        start.visitInsn(Opcodes.RETURN);
        start.visitMaxs(0, 0);
        start.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** An archive of classes: name, bytes, name, bytes. */
    private static void zips(Path path, Object... classes) throws IOException {
        try (OutputStream file = Files.newOutputStream(path);
                java.util.zip.ZipOutputStream zip = new java.util.zip.ZipOutputStream(file)) {
            for (int i = 0; i < classes.length; i += 2) {
                zip.putNextEntry(new java.util.zip.ZipEntry(classes[i] + ".class"));
                zip.write((byte[]) classes[i + 1]);
                zip.closeEntry();
            }
        }
    }

    /** Classic IC2, an EE that reads it, a chest mod that reads it under isModLoaded, and IC2 1.2.5 in mods/. */
    private static Path pack() throws IOException {
        Path game = Files.createTempDirectory("samemodrefs");
        zip(game.resolve("ic2.zip"), "mod_IC2.class", type("mod_IC2", null, false));
        zip(game.resolve("ee.zip"), "mod_EE.class", type("mod_EE", "Collector", false));
        zip(game.resolve("chests.zip"), "mod_Chest.class", type("mod_Chest", null, true));
        Files.write(game.resolve("jarmods.list"), "ic2.zip\nee.zip\nchests.zip\n".getBytes(StandardCharsets.UTF_8));
        Files.createDirectories(game.resolve("mods"));
        zip(game.resolve("mods/ic2-125.zip"), "mod_IC2.class", "getVersion load");
        return game;
    }

    /**
     * A class: {@code mod_IC2} holds a static field {@code ore}; another reads it in its static start, under
     * {@code ModLoader.isModLoaded("mod_IC2")} when {@code guarded}, and keeps {@code id} as a string constant.
     */
    private static byte[] type(String name, String id, boolean guarded) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC, name, null, "java/lang/Object", null);
        if (name.equals("mod_IC2")) {
            writer.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "ore", "I", null, null).visitEnd();
            writer.visitEnd();
            return writer.toByteArray();
        }
        MethodVisitor start = writer.visitMethod(Opcodes.ACC_STATIC, "<clinit>", "()V", null, null);
        start.visitCode();
        Label after = new Label();
        if (guarded) {
            start.visitLdcInsn("mod_IC2");
            start.visitMethodInsn(Opcodes.INVOKESTATIC, "ModLoader", "isModLoaded", "(Ljava/lang/String;)Z", false);
            start.visitJumpInsn(Opcodes.IFEQ, after);
        }
        start.visitFieldInsn(Opcodes.GETSTATIC, "mod_IC2", "ore", "I");
        start.visitInsn(Opcodes.POP);
        start.visitLabel(after);
        if (id != null) {
            start.visitLdcInsn(id);
            start.visitInsn(Opcodes.POP);
        }
        start.visitInsn(Opcodes.RETURN);
        start.visitMaxs(0, 0);
        start.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static void gzip(Path file, String nbt) throws IOException {
        try (OutputStream out = new GZIPOutputStream(Files.newOutputStream(file))) {
            out.write(nbt.getBytes(StandardCharsets.ISO_8859_1));
        }
    }
}
