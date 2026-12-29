package lazuria.tests;

import static lazuria.tests.ResolveTests.archive;
import static lazuria.tests.ResolveTests.check;
import static lazuria.tests.ResolveTests.config;
import static lazuria.tests.ResolveTests.pack;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import lazuria.launch.Resolve;

public final class ClassicClaimsTests {
    private ClassicClaimsTests() {
    }

    public static void testClassicCollisionNeedsBothInstalledMods() throws Exception {
        Path game = Files.createTempDirectory("classic");
        config(game, "mod_Gear.cfg", "idBlockGear=200\n");
        config(game, "mod_Wheel.cfg", "idBlockWheel=200\n");
        Files.write(game.resolve("jarmods.list"), "base.zip\n".getBytes(StandardCharsets.UTF_8));
        archive(game.resolve("base.zip"), "ModLoader.class", "BaseMod.class", "mod_Gear.class", "mod_Lamp.class");
        String before = Resolve.plan(game, false).report("f");
        check(before.endsWith("0 unresolved\n"), before);
        archive(game.resolve("base.zip"), "ModLoader.class", "BaseMod.class", "mod_Gear.class", "mod_Wheel.class");
        Resolve plan = Resolve.plan(game, false);
        String report = plan.report("f");
        check(report.contains("refused ids.classic-collision block 200: claimed by config/mod_Gear.cfg config/mod_Wheel.cfg"),
                report);
        check(plan.identity() && plan.agreement().isEmpty() && !report.contains("reserved"), report);
        config(game, "mod_Wheel.cfg", "idBlockWheel=201\n");
        String after = Resolve.plan(game, false).report("f");
        check(after.endsWith("0 unresolved\n"), after);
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

}
