package lazuli.loader.tests;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.GZIPOutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import lazuli.loader.launch.Resolve;

/** The same mod in two ecosystems runs once (loader/docs/RESOLVER.md, "The same mod"). */
public final class SameModTests {
    private SameModTests() {
    }

    /** A classic jar-mod and a 1.2.5 archive with one mod class: the classic copy runs, the other is named. */
    public static void testTheClassicCopyOfAModRunsAndTheOtherIsNamed() throws Exception {
        Path game = pack();
        Resolve plan = Resolve.plan(game, false);
        String report = plan.report("f");
        check(report.contains("conflict mods.same-mod ic2: one mod in classic and bridge-1.2.5: the classic copy runs"
                + " -> kept ic2.zip; not loaded: mods/ic2-125.zip"), report);
        check(report.contains("evidence mods.same-mod ic2: ic2.zip (classic, mod class mod_IC2)"), report);
        check(plan.blocked(game).contains(game.resolve("mods/ic2-125.zip").toAbsolutePath().normalize()),
                "the 1.2.5 copy is loaded");
        check(plan.agreement().contains("plan conflict mods.same-mod ic2: one mod in classic and bridge-1.2.5: the"
                + " classic copy runs\n"), plan.agreement());
        plan.write(game);
        String json = new String(Files.readAllBytes(game.resolve(Resolve.PLAN)), StandardCharsets.UTF_8);
        check(json.contains("\"same_mod\":{\"blocked\":{\"mods/ic2-125.zip\":\"ic2\"}"), json);
    }

    /** A Fabric mod named by a curated alias, and the mod that requires it, leave with it. */
    public static void testAModThatRequiresABlockedCopyLeavesWithIt() throws Exception {
        Path game = pack();
        zip(game.resolve("aether.zip"), "mod_Aether.class", "");
        Files.write(game.resolve("jarmods.list"), "ic2.zip\naether.zip\n".getBytes(StandardCharsets.UTF_8));
        zip(game.resolve("mods/aether-stapi.jar"), "fabric.mod.json",
                "{\"id\":\"aether\",\"name\":\"Aether\",\"depends\":{\"stationapi\":\"*\"}}");
        zip(game.resolve("mods/aetherex.jar"), "fabric.mod.json",
                "{\"id\":\"aetherex\",\"depends\":{\"stationapi\":\"*\",\"aether\":\"*\"}}");
        String report = Resolve.plan(game, false).report("f");
        check(report.contains("not loaded: mods/aether-stapi.jar"), report);
        check(report.contains("conflict mods.same-mod aetherex: requires aether, which is not loaded -> not loaded:"
                + " mods/aetherex.jar"), report);
    }

    /** {@code [mods.prefer]} keeps the copy the player names; a name with no copy there is refused. */
    public static void testThePlayerChoosesTheCopy() throws Exception {
        Path game = pack();
        Files.write(game.resolve("lazuria.toml"), "[mods.prefer]\nic2 = \"1.2.5\"\n".getBytes(StandardCharsets.UTF_8));
        String report = Resolve.plan(game, false).report("f");
        check(report.contains("the bridge-1.2.5 copy runs -> kept mods/ic2-125.zip; not loaded: ic2.zip"), report);
        Files.write(game.resolve("lazuria.toml"), "[mods.prefer]\nic2 = \"stationapi\"\n".getBytes(StandardCharsets.UTF_8));
        report = Resolve.plan(game, false).report("f");
        check(report.contains("refused mods.prefer ic2: [mods.prefer] names stationapi") && report.endsWith(
                "1 unresolved\n"), report);
    }

    /** A StationAPI world holding a blocked copy's blocks refuses the launch, naming them. */
    public static void testAWorldHoldingTheBlockedCopysBlocksIsRefused() throws Exception {
        Path game = pack();
        zip(game.resolve("mods/aether-stapi.jar"), "fabric.mod.json", "{\"id\":\"aether\",\"depends\":{\"stationapi\":\"*\"}}");
        zip(game.resolve("aether.zip"), "mod_Aether.class", "");
        Files.write(game.resolve("jarmods.list"), "ic2.zip\naether.zip\n".getBytes(StandardCharsets.UTF_8));
        Path world = Files.createDirectories(game.resolve("saves/world"));
        String name = "aether:holystone";
        byte[] nbt = ("\u0008\u0000\u0002idstationapi:x\u0000" + (char) name.length() + name).getBytes(
                StandardCharsets.ISO_8859_1);
        try (OutputStream out = new GZIPOutputStream(Files.newOutputStream(world.resolve("level.dat")))) {
            out.write(nbt);
        }
        String report = Resolve.plan(game, false).report("f");
        check(report.contains("refused mods.same-mod-world saves/world: holds aether's blocks, items or entities"
                + " (aether:holystone) from mods/aether-stapi.jar"), report);
        zip(game.resolve("mods/other.jar"), "fabric.mod.json", "{\"id\":\"harderthanaether\"}");
        Files.delete(world.resolve("level.dat"));
        check(Resolve.plan(game, false).report("f").endsWith("0 unresolved\n"), "a world without the blocks refused");
    }

    /** IC2 as a jar-mod, IC2 1.2.5 in mods/ and a StationAPI mod. */
    private static Path pack() throws IOException {
        Path game = Files.createTempDirectory("samemod");
        zip(game.resolve("ic2.zip"), "mod_IC2.class", "");
        Files.write(game.resolve("jarmods.list"), "ic2.zip\n".getBytes(StandardCharsets.UTF_8));
        Files.createDirectories(game.resolve("mods"));
        zip(game.resolve("mods/ic2-125.zip"), "mod_IC2.class", "getVersion load");
        zip(game.resolve("mods/walls.jar"), "fabric.mod.json", "{\"id\":\"walls\",\"depends\":{\"stationapi\":\"*\"}}");
        return game;
    }

    private static void zip(Path path, String entry, String body) throws IOException {
        try (OutputStream file = Files.newOutputStream(path); ZipOutputStream zip = new ZipOutputStream(file)) {
            zip.putNextEntry(new ZipEntry(entry));
            zip.write(body.getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
