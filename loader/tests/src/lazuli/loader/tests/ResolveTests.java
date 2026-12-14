package lazuli.loader.tests;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import lazuli.loader.launch.Resolve;

/** The resolver's plan: identity with one ecosystem, named conflicts and refusals with several. */
public final class ResolveTests {
    private ResolveTests() {
    }

    public static void testOneEcosystemIsTheIdentity() throws Exception {
        Path game = Files.createTempDirectory("resolve");
        archive(game.resolve("modloader.zip"), "ModLoader.class", "BaseMod.class", "uu.class");
        archive(game.resolve("forge.zip"), "uu.class", "forge/ForgeHooks.class");
        Files.write(game.resolve("jarmods.list"), "modloader.zip\nforge.zip\n".getBytes(StandardCharsets.UTF_8));
        Resolve plan = Resolve.plan(game, false);
        check(plan.identity(), "a classic pack alone is not the identity");
        String fingerprint = plan.write(game);
        String json = new String(Files.readAllBytes(game.resolve(Resolve.PLAN)), StandardCharsets.UTF_8);
        check(json.startsWith("{\"schema\":\"lazuli.resolve.v1\",\"identity\":true"), json);
        check(json.contains("\"rules\":[]") && json.contains("\"refusals\":[]"), json);
        check(json.contains("\"ids\":{\"planned\":false,\"entries\":[]}"), "the identity plan plans ids: " + json);
        check(json.contains("the last in jarmods.list wins: forge.zip"), "the jar-mod order is not reported: " + json);
        check(fingerprint.equals(Resolve.plan(game, false).write(game)), "the fingerprint is not stable");
        check(plan.agreement().isEmpty(), "the identity plan adds lines to the host's tables");
    }

    public static void testGuestsShareThePlanWithoutFileNames() throws Exception {
        Path game = Files.createTempDirectory("resolve");
        archive(game.resolve("forge-1.0.7.zip"), "uu.class");
        Files.write(game.resolve("jarmods.list"), "forge-1.0.7.zip\n".getBytes(StandardCharsets.UTF_8));
        Files.createDirectories(game.resolve("mods"));
        archive(game.resolve("mods/walls.jar"), "fabric.mod.json");
        String host = Resolve.plan(game, false).agreement();
        Files.move(game.resolve("forge-1.0.7.zip"), game.resolve("forge.zip"));
        Files.write(game.resolve("jarmods.list"), "forge.zip\n".getBytes(StandardCharsets.UTF_8));
        check(host.equals(Resolve.plan(game, false).agreement()), "a renamed archive changed the plan");
        check(host.startsWith("plan fingerprint ") && host.contains("plan ecosystems classic stationapi\n")
                && host.contains("plan rule mining: "), host);
        Files.delete(game.resolve("mods/walls.jar"));
        check(Resolve.plan(game, false).agreement().isEmpty(), "a classic pack alone has plan lines");
    }

    public static void testStationApiWithForgeIsResolvedAndRefusalsAreNamed() throws Exception {
        Path game = Files.createTempDirectory("resolve");
        archive(game.resolve("forge.zip"), "uu.class");
        Files.write(game.resolve("jarmods.list"), "forge.zip\n".getBytes(StandardCharsets.UTF_8));
        Files.createDirectories(game.resolve("mods"));
        archive(game.resolve("mods/walls.jar"), "fabric.mod.json");
        archive(game.resolve("mods/cross.zip"), "mod_Cross.class");
        Resolve plan = Resolve.plan(game, true);
        check(!plan.identity(), "three ecosystems were taken for one");
        String report = plan.report("f");
        check(report.contains("ecosystem stationapi mods/walls.jar"), report);
        check(report.contains("rule mining: StationAPI for the blocks its mods define"), report);
        check(report.contains("refused bridge125.side mods/cross.zip"), report);
        check(report.endsWith("1 unresolved\n"), report);
        check(report.contains("ids block 1-255 classic bridge-1.2.5: asked\n")
                && report.contains("ids block 256- stationapi: planned\n")
                && report.contains("ids item 256-31999 classic bridge-1.2.5 stationapi: recorded\n"), report);
        plan.write(game);
        String json = new String(Files.readAllBytes(game.resolve(Resolve.PLAN)), StandardCharsets.UTF_8);
        check(json.contains("\"ids\":{\"planned\":true,\"entries\":[{\"kind\":\"block\",\"id\":\"1-255\""), json);
        check(plan.agreement().contains("plan ids block 256- stationapi: planned\n"), plan.agreement());
    }

    public static void testClassicIdsFromIdResolverAreReserved() throws Exception {
        Path game = Files.createTempDirectory("resolve");
        archive(game.resolve("forge.zip"), "uu.class");
        Files.write(game.resolve("jarmods.list"), "forge.zip\n".getBytes(StandardCharsets.UTF_8));
        Files.createDirectories(game.resolve("mods"));
        archive(game.resolve("mods/walls.jar"), "fabric.mod.json");
        Files.createDirectories(game.resolve("config"));
        Files.write(game.resolve("config/IDResolverknownIDs.properties"), ("#IDs\n"
                + "BlockID.uu|mod_Nether|212=31835\nBlockID.BlockTreasureChest|mod_Aether|188=188\n"
                + "BlockID.uu|mod_Nether|213=31836\nItemID.ItemNetherSoup|mod_Nether|2378=300\n")
                .getBytes(StandardCharsets.UTF_8));
        String report = Resolve.plan(game, false).report("f");
        check(report.contains("ids block 188 31835-31836 classic: reserved\n"), report);
        check(report.contains("ids item 188 300 31835-31836 classic: reserved\n"), report);
    }

    /** A zip with the named entries; fabric.mod.json depends on stationapi, mod_ classes declare getVersion. */
    private static void archive(Path path, String... entries) throws IOException {
        try (OutputStream file = Files.newOutputStream(path); ZipOutputStream zip = new ZipOutputStream(file)) {
            for (String entry : entries) {
                zip.putNextEntry(new ZipEntry(entry));
                String body = entry.equals("fabric.mod.json") ? "{\"depends\":{\"stationapi\":\"*\"}}"
                        : entry.startsWith("mod_") ? "getVersion load" : "";
                zip.write(body.getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
