package lazuria.tests;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import lazuria.launch.Resolve;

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
        check(json.startsWith("{\"schema\":\"lazuria.resolve.v1\",\"identity\":true"), json);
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

    /** The 1.2.5 mod set is in the agreement even alone, by content: the 1.2.5 channel opens only for it. */
    public static void testGuestsShareThe125ModSet() throws Exception {
        Path game = Files.createTempDirectory("resolve");
        Files.createDirectories(game.resolve("mods"));
        archive(game.resolve("mods/chests.zip"), "mod_Chests.class");
        Resolve alone = Resolve.plan(game, false);
        String host = alone.agreement();
        check(alone.identity() && host.startsWith("plan fingerprint ") && host.contains(Resolve.MODS_125), host);
        Files.move(game.resolve("mods/chests.zip"), game.resolve("mods/renamed.zip"));
        check(host.equals(Resolve.plan(game, false).agreement()), "a renamed 1.2.5 archive changed the plan");
        archive(game.resolve("mods/renamed.zip"), "mod_Chests.class", "extra.class");
        check(!host.equals(Resolve.plan(game, false).agreement()), "another 1.2.5 archive kept the plan");
        Files.delete(game.resolve("mods/renamed.zip"));
        check(Resolve.plan(game, false).agreement().isEmpty(), "no 1.2.5 mod and still plan lines");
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
        check(report.contains("ids item 188 300 2378 31835-31836 classic: reserved\n"), report);
    }

    public static void testClassicConfigIdsAreReservedAndCollisionsRefused() throws Exception {
        Path game = pack(false);
        config(game, "IC2.cfg", "# Configuration file\ngeneral {\n   Diamond Chest GUI ID=82\n}\nblock {\n"
                + "   blockMachine=200\n   blockChest=54\n}\nitem {\n   itemBattery=5000\n}\n");
        config(game, "mod_Rails.cfg", "#idBlockRail (int:200)\nidBlockRail=200\nidItemTicket=5000\n"
                + "idEntityFloatingBlock=80\nidBlockSafe=54\nrarityRail=8\n");
        Resolve plan = Resolve.plan(game, false);
        String report = plan.report("f");
        check(report.contains("ids block 54 200 classic: reserved\n"), report);
        check(report.contains("ids item 54 200 5256 classic: reserved\n"), report);
        check(report.contains("refused ids.classic-collision block 200: claimed by config/IC2.cfg config/mod_Rails.cfg\n")
                && report.contains("refused ids.classic-collision item 5256: claimed by config/IC2.cfg"), report);
        check(report.contains("conflict ids.claim block 54: several classic mods replace one game block -> a classic mod"
                + " replacing a game entry takes its number: the last to load\n"), report);
        check(report.endsWith("2 unresolved\n") && !report.contains(" 80 "), report);
        check(!plan.agreement().contains("reserved") && !plan.agreement().contains("ids.claim"), plan.agreement());
        boolean refused = false;
        try {
            plan.refuseIds();
        } catch (IllegalStateException expected) {
            refused = expected.getMessage().startsWith("ids.classic-collision block 200: ");
        }
        check(refused, "a classic collision does not stop the launch");
        plan.write(game);
        String json = new String(Files.readAllBytes(game.resolve(Resolve.PLAN)), StandardCharsets.UTF_8);
        check(json.contains("{\"code\":\"ids.classic-collision\",\"subject\":\"block 200\","), json);
        Files.delete(game.resolve("mods/walls.jar"));
        Resolve alone = Resolve.plan(game, false);
        String single = alone.report("f");
        check(alone.identity() && single.endsWith("\n0 unresolved\n") && !single.contains("\nids ")
                && !single.contains("ids.claim") && alone.agreement().isEmpty(), single);
    }

    /** {@code level-seed} is a long as often as not: no id, in a property file beside the game or in config/. */
    public static void testALongNumberInASettingsFileIsNoId() throws Exception {
        Path game = pack(false);
        Files.write(game.resolve("server.properties"), "level-seed=1398610303385162448\nserver-port=25565\n"
                .getBytes(StandardCharsets.UTF_8));
        config(game, "mod_Rails.cfg", "idBlockRail=200\nidBlockLong=99999999999\n");
        String report = Resolve.plan(game, false).report("f");
        check(report.contains("ids block 200 classic: reserved\n"), report);
    }

    public static void testIdResolverSettlesClassicAsks() throws Exception {
        Path game = pack(true);
        config(game, "IC2.cfg", "block {\n   blockMachine=200\n   blockOre=210\n}\n");
        config(game, "mod_Rails.cfg", "idBlockRail=200\nidBlockSign=210\n");
        config(game, "IDResolverknownIDs.properties", "BlockID.ic2.BlockMachine|mod_IC2|200=201\n");
        String report = Resolve.plan(game, false).report("f");
        check(report.contains("ids block 200-201 210 classic: reserved\n"), report);
        check(!report.contains("block 200:"), report);
        check(report.contains("conflict ids.claim block 210: several classic mods ask for one number -> ID Resolver"),
                report);
        check(report.endsWith("0 unresolved\n"), report);
    }

    public static void testTheLastLaunchsClassicNumbersAreReserved() throws Exception {
        Path game = pack(false);
        Files.write(game.resolve("resolver-classic-ids.txt"), ("block 300\nitem 4000\n"
                + "conflict item 4100 stonewall:wall\nconflict item 4200 modloader:item_4200\n")
                .getBytes(StandardCharsets.UTF_8));
        String report = Resolve.plan(game, false).report("f");
        check(report.contains("ids block 300 classic: reserved\n") && report.contains("ids item 300 4000 4100 classic: reserved\n"),
                report);
        check(report.contains("conflict ids.claim item 4100: a classic mod asked at the last launch for the number "
                + "stonewall:wall held -> reserved: StationAPI numbers around it\n"), report);
        check(report.contains("refused ids.classic-collision item 4200: two classic mods registered it"), report);
    }

    /** RedPower 1.2.5's file nests its categories (blocks { lighting { } }): the outer one names the kind. */
    public static void testNestedCategoriesOfA125FileAreReserved() throws Exception {
        Path game = pack(false);
        Files.createDirectories(game.resolve("era125/redpower"));
        Files.write(game.resolve("era125/redpower/redpower.cfg"), ("blocks {\n    lighting {\n        lampOff.id=31566\n"
                + "    }\n\n    logic.logic.id=31570\n}\n\nenchant.disjunction.id=79\nitems {\n    base {\n"
                + "        lumar.id=1000\n    }\n}\n").getBytes(StandardCharsets.UTF_8));
        String report = Resolve.plan(game, false).report("f");
        check(report.contains("ids block 31566 31570 classic: reserved\n"), report);
        check(report.contains("ids item 1256 31566 31570 classic: reserved\n"), report);
    }

    /**
     * The id file a 1.2.5 archive carries as its defaults is reserved before the mod writes its own, and with StationAPI
     * installed 1.2.5's discs Beta lacks are too.
     */
    public static void testA125ArchivesDefaultIdsAreReserved() throws Exception {
        Path game = pack(false);
        Files.createDirectories(game.resolve("mods"));
        try (OutputStream file = Files.newOutputStream(game.resolve("mods/redpower.zip"));
                ZipOutputStream zip = new ZipOutputStream(file)) {
            zip.putNextEntry(new ZipEntry("mod_RedPowerCore.class"));
            zip.write("getVersion load".getBytes(StandardCharsets.UTF_8));
            zip.putNextEntry(new ZipEntry("eloraam/core/default.cfg"));
            zip.write("items {\n\tbase {\n\t\tlumar.id=1000\n\t}\n}\n".getBytes(StandardCharsets.UTF_8));
        }
        String report = Resolve.plan(game, false).report("f");
        check(report.contains("ids item 1256 2258-2266 classic: reserved\n") && report.endsWith("0 unresolved\n"), report);
    }

    /**
     * A classic pack with 1.2.5 mods and no StationAPI reserves what the files name too: 1.2.5's nether brick had moved
     * to the number of a Railcraft file brought from 1.2.5.
     */
    public static void testAClassicPackWithA125ModReservesWhatItsFilesName() throws Exception {
        Path game = Files.createTempDirectory("resolve");
        Files.createDirectories(game.resolve("mods"));
        Files.createDirectories(game.resolve("config/railcraft"));
        archive(game.resolve("forge.zip"), "uu.class");
        Files.write(game.resolve("jarmods.list"), "forge.zip\n".getBytes(StandardCharsets.UTF_8));
        try (OutputStream file = Files.newOutputStream(game.resolve("mods/railcraft.zip"));
                ZipOutputStream zip = new ZipOutputStream(file)) {
            zip.putNextEntry(new ZipEntry("mod_Railcraft.class"));
            zip.write("getVersion load".getBytes(StandardCharsets.UTF_8));
        }
        Files.write(game.resolve("config/railcraft/railcraft.cfg"), "block {\n   block.utility=4094\n}\n"
                .getBytes(StandardCharsets.UTF_8));
        String report = Resolve.plan(game, false).report("f");
        check(report.contains("ids block 4094 classic: reserved\n"), report);
    }

    /** Rule {@code ids.era125-search}: a mod's own search reads a file's numbers as taken, the record's as free. */
    public static void testTheBridgeSeesTheFilesClaimsWithoutTheRecord() throws Exception {
        Path game = pack(false);
        Files.write(game.resolve("MineColony.properties"), "MinerBlockID=850\n".getBytes(StandardCharsets.UTF_8));
        Files.write(game.resolve("resolver-classic-ids.txt"), "block 467\nitem 4000\n".getBytes(StandardCharsets.UTF_8));
        Map<String, String> claimed = Resolve.plan(game, false).claimed;
        check(claimed.toString().equals("{block=850, item=850}"), "the file's claim, not the record's: " + claimed);
    }

    public static void testClassicIdsInAModsOwnPropertyFilesAreReserved() throws Exception {
        Path game = pack(false);
        Files.write(game.resolve("MineColony.properties"), "[Block IDs]\nMinerBlockID=850\nLumberjackBlockID=858\n"
                .getBytes(StandardCharsets.UTF_8));
        Files.createDirectories(game.resolve("mods/zipline"));
        Files.write(game.resolve("mods/zipline/zipline.txt"), ("rope.blockID=31200\nrope.texture=/zipline/rope.png\n"
                + "arrowRope.itemID=31204\n").getBytes(StandardCharsets.UTF_8));
        Files.write(game.resolve("options.txt"), "renderDistance=2\nkey_jump=57\n".getBytes(StandardCharsets.UTF_8));
        String report = Resolve.plan(game, false).report("f");
        check(report.contains("ids block 850 858 31200 classic: reserved\n"), report);
        check(report.contains("ids item 850 858 31200 31460 classic: reserved\n"), report);
        check(report.endsWith("0 unresolved\n"), report);
    }

    /** A flat config file (CodeChickenCore's EnderStorage.cfg) reads as a property file: its {@code block.id}. */
    public static void testAFlatConfigFilesBlockIdIsReserved() throws Exception {
        Path game = pack(false);
        config(game, "EnderStorage.cfg", "#EnderStorage Configuration File\n\nblock.id=1451\n\nchest-size=1\n");
        String report = Resolve.plan(game, false).report("f");
        check(report.contains("ids block 1451 classic: reserved\n") && report.endsWith("0 unresolved\n"), report);
    }

    /**
     * BuildCraft 3 keeps its Forge config in its own folder ({@code buildcraft/config}): its numbers are reserved, so
     * StationAPI numbers around its pipes, and they claim no number another file claims (only reserve).
     */
    public static void testAModsOwnFolderConfigIsReserved() throws Exception {
        Path game = pack(false);
        Files.createDirectories(game.resolve("buildcraft/config"));
        Files.write(game.resolve("buildcraft/config/buildcraft.cfg"), ("# Configuration file\n\nblock {\n"
                + "   pipe.id=166\n}\n\nitem {\n   pipeItemsWood.id=4050\n}\n").getBytes(StandardCharsets.UTF_8));
        config(game, "other.cfg", "block {\n   machine=166\n}\n");
        String report = Resolve.plan(game, false).report("f");
        check(report.contains("ids block 166 classic: reserved\n") && report.contains("ids item 166 4306 classic: "
                + "reserved\n") && report.endsWith("0 unresolved\n"), report);
    }

    /**
     * A pack alone keeps its ids: the files of a mod's own folder and era125/ reserve numbers only with classic mods
     * beside StationAPI. A StationAPI pack alone and a classic pack alone (the identity plan) get
     * the same plan with BuildCraft's files as without them, so StationAPI numbers their content as before.
     */
    public static void testAPackAloneKeepsItsPlanWithOwnFolderConfig() throws Exception {
        for (boolean station : new boolean[] {true, false}) {
            Path game = Files.createTempDirectory("resolve");
            Files.createDirectories(game.resolve("mods"));
            if (station) {
                archive(game.resolve("mods/walls.jar"), "fabric.mod.json");
            } else {
                archive(game.resolve("forge.zip"), "uu.class");
                Files.write(game.resolve("jarmods.list"), "forge.zip\n".getBytes(StandardCharsets.UTF_8));
            }
            String before = Resolve.plan(game, false).report("f");
            for (String folder : new String[] {"buildcraft/config", "era125/buildcraft/config"}) {
                Files.createDirectories(game.resolve(folder));
                Files.write(game.resolve(folder + "/buildcraft.cfg"), "block {\n   oilStill.id=217\n}\n"
                        .getBytes(StandardCharsets.UTF_8));
            }
            String after = Resolve.plan(game, false).report("f");
            check(before.equals(after) && !after.contains("reserved"), before + "\n---\n" + after);
        }
    }

    /** A Forge-format {@code .conf} file (Forestry 1.2.5's) is read as a Forge config; another {@code .conf} is not. */
    public static void testAForgeConfFilesIdsAreReserved() throws Exception {
        Path game = pack(false);
        config(game, "forestry/base.conf", "# Configuration file\n\nblock {\n   machine=31463\n}\n\nitem {\n"
                + "   cratedApples=31070\n}\n");
        config(game, "shaders.conf", "blockID=900\n");
        String report = Resolve.plan(game, false).report("f");
        check(report.contains("ids block 31463 classic: reserved\n") && report.contains("31326")
                && !report.contains(" 900 ") && report.endsWith("0 unresolved\n"), report);
    }

    /** Forge as a jar-mod (with ID Resolver when asked) and a StationAPI mod. */
    /**
     * What is known before the game is in the plan (the texture and recipe owners, the achievements screen's pages);
     * what only the running game finds is the last launch's findings record, marked by its plan.
     */
    public static void testOwnersBeforeTheGameAndFindingsOfTheLastLaunch() throws Exception {
        Path game = Files.createTempDirectory("resolve");
        archive(game.resolve("modloader.zip"), "ModLoader.class", "BaseMod.class", "xm.class", "ACPage.class");
        Files.write(game.resolve("jarmods.list"), "modloader.zip\n".getBytes(StandardCharsets.UTF_8));
        Files.createDirectories(game.resolve("mods"));
        try (java.util.zip.ZipOutputStream zip = new java.util.zip.ZipOutputStream(
                Files.newOutputStream(game.resolve("mods/pages.jar")))) {
            zip.putNextEntry(new java.util.zip.ZipEntry("fabric.mod.json"));
            zip.write("{\"id\":\"pages\",\"depends\":{\"stationapi\":\"*\"}}".getBytes(StandardCharsets.UTF_8));
            zip.putNextEntry(new java.util.zip.ZipEntry("pages/Pages.class"));
            zip.write("net/modificationstation/stationapi/api/client/gui/screen/achievement/AchievementPage"
                    .getBytes(StandardCharsets.UTF_8));
        }
        Resolve plan = Resolve.plan(game, false);
        String report = plan.report("f");
        check(report.contains("rule textures: StationAPI's atlas") && report.contains("rule recipes: the recipe plan"),
                report);
        check(report.contains("conflict classes.achievements-owner xm:") && report.contains("joins its list: mods/pages.jar"),
                report);
        check(plan.agreement().contains("plan conflict classes.achievements-owner xm: a jar-mod's achievements screen"),
                plan.agreement());
        Files.write(game.resolve("resolver-launch.txt"), "# plan old\n".getBytes(StandardCharsets.UTF_8));
        Files.write(game.resolve("resolver-findings.txt"), "# plan old\nids.unreserved classic blocks: 850\n"
                .getBytes(StandardCharsets.UTF_8));
        plan.write(game);
        String json = new String(Files.readAllBytes(game.resolve(Resolve.PLAN)), StandardCharsets.UTF_8);
        check(json.contains("\"findings\":{\"plan\":\"old\",\"current\":false,\"lines\":"
                + "[\"ids.unreserved classic blocks: 850\"]}") && !json.contains("log_only"), json);
    }

    private static Path pack(boolean idResolver) throws IOException {
        Path game = Files.createTempDirectory("resolve");
        archive(game.resolve("forge.zip"), "uu.class");
        String list = "forge.zip\n";
        if (idResolver) {
            archive(game.resolve("idresolver.zip"), "IDResolver.class", "uu.class");
            list += "idresolver.zip\n";
        }
        Files.write(game.resolve("jarmods.list"), list.getBytes(StandardCharsets.UTF_8));
        Files.createDirectories(game.resolve("mods"));
        archive(game.resolve("mods/walls.jar"), "fabric.mod.json");
        return game;
    }

    private static void config(Path game, String name, String text) throws IOException {
        Files.createDirectories(game.resolve("config").resolve(name).getParent());
        Files.write(game.resolve("config").resolve(name), text.getBytes(StandardCharsets.UTF_8));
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
