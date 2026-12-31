package lazuria.tests;

import static lazuria.tests.RunTests.check;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import lazuria.core.config.ConfiguredEnvironment;
import lazuria.core.config.TomlFile;
import lazuria.api.Environment;
import lazuria.api.LoaderException;
import lazuria.api.Side;

/** lazuria.toml and server.properties: one rule per file, conflicts named by line. */
public final class ConfigTests {
    private ConfigTests() {
    }

    private static Environment client(Path game, String mode) {
        Environment base = DiscoveryTests.environment(game);
        return new Environment() {
            public String gameVersion() {
                return base.gameVersion();
            }

            public Side side() {
                return Side.CLIENT;
            }

            public String host() {
                return base.host();
            }

            public Path gameDir() {
                return game;
            }

            public Path modsDir() {
                return base.modsDir();
            }

            public Path configDir() {
                return base.configDir();
            }

            public Path cacheDir() {
                return base.cacheDir();
            }

            public String property(String key, String fallback) {
                return key.equals("host.mode") ? mode : fallback;
            }
        };
    }

    private static String message(Runnable action) {
        try {
            action.run();
        } catch (LoaderException error) {
            return error.getMessage();
        }
        throw new AssertionError("expected a refusal");
    }

    public static void testStockPolicyAcceptsAutoAndKeepsExplicitValues() throws Exception {
        Path dir = Files.createTempDirectory("stock-policy");
        Environment host = client(dir, "dedicated");
        for (String[] pair : new String[][] {{"\"auto\"", "auto"}, {"true", "on"}, {"false", "off"}}) {
            ConfiguredEnvironment settings = ConfiguredEnvironment.of(host, "[host]\nallow_vanilla = " + pair[0] + "\n");
            check(settings.property("host.allow-vanilla", "off").equals(pair[1]), "stock policy " + pair[0]);
        }
    }

    public static void testFriendsResolvedBindingIsStableWithoutRewritingProperties() throws Exception {
        Path dir = Files.createTempDirectory("friends-host");
        Path file = dir.resolve("server.properties");
        Files.write(file, "server-ip=\nlazuria-network=local\n".getBytes(StandardCharsets.ISO_8859_1));
        Environment host = client(dir, "dedicated");
        ConfiguredEnvironment settings = ConfiguredEnvironment.of(host, "[host]\nnetwork_from_properties = true\n");
        check(settings.property("host.bind", "").equals("127.0.0.1"), "local preflight");
        check(settings.property("host.bind", "").equals(settings.friends.bind), "same listener");
        check(settings.serverProperties().get("server-ip").isEmpty(), "operator setting remains empty");
        check(ConfiguredEnvironment.of(host, "").property("host.bind", "other").isEmpty(), "other host profiles");
    }

    public static void testTomlReadsThePlaytestSubset() {
        TomlFile toml = TomlFile.parse("t.toml", "# c\n[host]\nmotd = \"a # b\" # note\npacket = 210\njoin = true\n"
                + "[side_split]\nonce = ['x', \"y\"]\n");
        check(toml.entries().get("host.motd").value.equals("a # b"), "string with #");
        check(toml.entries().get("host.packet").type.equals("integer"), "integer");
        check(toml.entries().get("side_split.once").value.equals("x,y"), "array");
        check(message(() -> TomlFile.parse("t.toml", "[host]\nport = 1.5\n")).contains("t.toml:2"), "float line");
        check(message(() -> TomlFile.parse("t.toml", "a.b = 1\n")).contains("dotted"), "dotted key");
    }

    /** The resolver's {@code [mods.prefer]} is a dotted table the loader's configuration reads past. */
    public static void testTheResolversDottedTableIsRead() throws Exception {
        Path game = Files.createTempDirectory("cfg");
        Environment env = ConfiguredEnvironment.of(client(game, "lan"), "[host]\nmotd = \"m\"\n\n[mods.prefer]\n"
                + "better-than-wolves = \"classic\"\nic2 = \"1.2.5\"\n");
        check(env.property("host.motd", "").equals("m"), "the host table after a dotted one");
        env = ConfiguredEnvironment.of(client(game, "lan"), "[mods.over]\n\"Arrows 1.0.zip\" = \"b.zip\"\n"
                + "\"a=b.zip\" = [\"c.zip\", \"d.zip\"]\n\n[host]\nmotd = \"n\"\n");
        check(env.property("host.motd", "").equals("n"), "a file's name in quotes as a key");
        check(message(() -> TomlFile.parse("t.toml", "\"a\"b = 1\n")).contains("dotted"), "signs after the quotes");
        check(message(() -> TomlFile.parse("t.toml", "[mods.]\n")).contains("dotted"), "an empty part");
    }

    public static void testUnknownKeysNameTheNearest() throws Exception {
        Path game = Files.createTempDirectory("cfg");
        String text = message(() -> ConfiguredEnvironment.of(client(game, "lan"), "[host]\nmotdd = \"x\"\n"));
        check(text.contains("lazuria.toml:2") && text.contains("host.motd"), text);
    }

    public static void testLanReadsVanillaKeysFromToml() throws Exception {
        Path game = Files.createTempDirectory("cfg");
        Environment env = ConfiguredEnvironment.of(client(game, "lan"),
                "[host]\nport = 25570\njoin = true\njoin_tls = \"required\"\n[commands]\nguest_commands = true\n[command_owners]\ntp = \"mod:spc\"\n");
        check(env.property("host.port", "0").equals("25570"), "port");
        check(env.property("host.join", "off").equals("on"), "on-off");
        check(env.property("host.join-tls", "auto").equals("required"), "join TLS");
        check(env.property("commands.guests", "off").equals("on"), "guests");
        check(env.property("commands.owners", "").equals("tp=mod:spc"), "owners");
        check(!Files.exists(game.resolve("server.properties")), "LAN writes no server.properties");
    }

    public static void testTheFirstHostAndGuestInTheGuide() throws Exception {
        String guide = new String(Files.readAllBytes(java.nio.file.Paths.get("docs/guides/host-a-modded-world.md")),
                StandardCharsets.UTF_8).replace("\r", "");
        Path host = Files.createTempDirectory("first-host");
        String properties = guide.split("```properties\n", 2)[1].split("```", 2)[0];
        Files.write(host.resolve("server.properties"), properties.getBytes(StandardCharsets.ISO_8859_1));
        Environment settings = ConfiguredEnvironment.of(client(host, "dedicated"), "");
        check(settings.property("host.online-mode", "true").equals("false"), "the retired login service");
        check(settings.property("host.white-list", "false").equals("true"), "friends only");
        check(settings.property("host.world", "").equals("world"), "the save folder");
        String guest = guide.substring(guide.indexOf("## 5. Give")).split("```toml\n", 2)[1].split("```", 2)[0];
        Environment joined = ConfiguredEnvironment.of(client(Files.createTempDirectory("guest"), "off"), guest);
        check(joined.property("host.join", "off").equals("on"), "the guest must request host sync");
    }

    public static void testDedicatedWritesOfficialDefaultsAndRefusesBothFiles() throws Exception {
        Path game = Files.createTempDirectory("cfg");
        Files.write(game.resolve("server.properties"), "#x\nlevel-name=town\nserver-port=25570\n"
                .getBytes(StandardCharsets.ISO_8859_1));
        Environment env = ConfiguredEnvironment.of(client(game, "dedicated"), "[host]\nmotd = \"m\"\n");
        check(env.property("host.world", "").equals("town"), "level-name");
        check(env.property("host.max-players", "").equals("20"), "default");
        Properties written = new Properties();
        written.load(Files.newInputStream(game.resolve("server.properties")));
        check(written.getProperty("view-distance").equals("10") && written.getProperty("level-name").equals("town"),
                "defaults written back");
        String text = message(() -> ConfiguredEnvironment.of(client(game, "dedicated"), "\n[host]\nport = 1\n"));
        check(text.contains("lazuria.toml:3") && text.contains("server.properties:") && text.contains("server-port"),
                text);
    }

    /** Beta's server has no spawn-protection key: a dedicated host reads the radius from lazuria.toml only. */
    public static void testSpawnProtectionLivesInLazuriaToml() throws Exception {
        Path game = Files.createTempDirectory("cfg");
        Environment env = ConfiguredEnvironment.of(client(game, "dedicated"), "[host]\nspawn_protection = 0\n");
        check(env.property("host.spawn-protection", "16").equals("0"), "lazuria.toml sets the radius");
        Properties written = new Properties();
        written.load(Files.newInputStream(game.resolve("server.properties")));
        check(!written.containsKey("spawn-protection"), "no spawn-protection written to server.properties");
        check(message(() -> ConfiguredEnvironment.of(client(game, "dedicated"), "[host]\nspawn_protection = \"x\"\n"))
                .contains("must be an integer"), "type");
        Files.write(game.resolve("server.properties"), "spawn-protection=4\n".getBytes(StandardCharsets.ISO_8859_1));
        String text = message(() -> ConfiguredEnvironment.of(client(game, "dedicated"), ""));
        check(text.contains("server.properties:1") && text.contains("host.spawn_protection"), text);
    }

    public static void testStationAloneCarriesWideIdsForHostAndGuest() throws Exception {
        Properties before = (Properties) System.getProperties().clone();
        try {
            Path game = Files.createTempDirectory("station");
            Path station = Files.createDirectories(game.resolve("mods")).resolve("station.jar");
            try (java.util.zip.ZipOutputStream zip = new java.util.zip.ZipOutputStream(Files.newOutputStream(station))) {
                zip.putNextEntry(new java.util.zip.ZipEntry("fabric.mod.json"));
                zip.write("{\"id\":\"stationapi\",\"version\":\"1\"}".getBytes(StandardCharsets.UTF_8));
            }
            check(lazuria.launch.Resolve.plan(game, false).identity(), "a sole pack still owns its numbering");
            lazuria.launch.Launch.prepare(game, false);
            for (String mode : new String[] {"off", "dedicated"}) {
                Environment env = ConfiguredEnvironment.of(client(game, mode), "[host]\njoin = true\n");
                check(env.property("ids.extend", "off").equals("on"), "wide packets on " + mode);
                check(env.property("ids.extend.storage", "").equals("loader"), "the high byte on " + mode);
            }
            Environment own = ConfiguredEnvironment.of(client(game, "off"),
                    "[ids]\nextend = false\nextend_storage = \"game\"\n");
            check(own.property("ids.extend", "on").equals("off") && own.property("ids.extend.storage", "").equals("game"),
                    "the plan forced its defaults over the player's settings");
            Files.delete(station);
            lazuria.launch.Launch.prepare(game, false);
            check(ConfiguredEnvironment.of(client(game, "off"), "").property("ids.extend", "off").equals("off"),
                    "a later vanilla launch kept wide ids");
        } finally {
            System.setProperties(before);
        }
    }

    /** A pack was shipped without {@code [ids] extend}: a guest saw half of a block's number, and its game ended. */
    public static void testAPackThatWidensTheChunkCarriesWideIds() throws Exception {
        Properties before = (Properties) System.getProperties().clone();
        try {
            Path game = Files.createTempDirectory("widened");
            Path jarMod = Files.createDirectories(game.resolve("jarmods")).resolve("more-ids.jar");
            try (java.util.zip.ZipOutputStream zip = new java.util.zip.ZipOutputStream(Files.newOutputStream(jarMod))) {
                zip.putNextEntry(new java.util.zip.ZipEntry("lm.class"));
                org.objectweb.asm.ClassWriter chunk = new org.objectweb.asm.ClassWriter(0);
                chunk.visit(org.objectweb.asm.Opcodes.V1_6, org.objectweb.asm.Opcodes.ACC_PUBLIC, "lm", null, "java/lang/Object", null);
                chunk.visitEnd();
                zip.write(chunk.toByteArray());
            }
            Files.write(game.resolve("jarmods.list"), "jarmods/more-ids.jar\n".getBytes(StandardCharsets.UTF_8));
            for (boolean server : new boolean[] {false, true}) {
                lazuria.launch.Launch.prepare(game, server);
                for (String mode : new String[] {"off", "dedicated"}) {
                    Environment env = ConfiguredEnvironment.of(client(game, mode), "");
                    check(env.property("ids.extend", "off").equals(server ? "off" : "on"), "wide packets, server " + server);
                    check(env.property("ids.extend.storage", "").isEmpty(), "the jar-mod keeps its own high bytes");
                }
            }
        } finally {
            System.setProperties(before);
        }
    }

    public static void testWindowsSettingsKeepTheFirstKey() throws Exception {
        Path game = Files.createTempDirectory("settings");
        Files.write(game.resolve("lazuria.toml"), "\uFEFF[host]\r\njoin = true\r\n".getBytes(StandardCharsets.UTF_8));
        check(ConfiguredEnvironment.of(client(game, "off")).property("host.join", "off").equals("on"), "guest join");
        Path file = game.resolve("server.properties");
        Files.write(file, "\uFEFFwhite-list=true\r\nmotd=caf\u00e9\r\n".getBytes(StandardCharsets.UTF_8));
        lazuria.core.config.ServerPropertiesFile settings = new lazuria.core.config.ServerPropertiesFile(file);
        check(settings.get("white-list").equals("true") && settings.line("white-list") == 1, "first property ignored");
        check(settings.get("motd").equals("caf\u00e9"), "marked UTF-8");
        Files.write(file, "motd=caf\u00e9\r\n".getBytes(StandardCharsets.ISO_8859_1));
        check(new lazuria.core.config.ServerPropertiesFile(file).get("motd").equals("caf\u00e9"), "Beta properties");
        Path names = game.resolve("white-list.txt");
        Files.write(names, "\uFEFFGuest1\r\nGuest2\r\n".getBytes(StandardCharsets.UTF_8));
        check(lazuria.launch.inputs.SettingsText.lines(names).equals(java.util.Arrays.asList("Guest1", "Guest2")),
                "first player name changed");
    }

    public static void testSystemPropertiesWin() throws Exception {
        Path game = Files.createTempDirectory("cfg");
        System.setProperty("lazuria.host.motd", "cli");
        try {
            Environment env = ConfiguredEnvironment.of(client(game, "lan"), "[host]\nmotd = \"file\"\n");
            check(env.property("host.motd", "").equals("cli"), "command line wins");
        } finally {
            System.clearProperty("lazuria.host.motd");
        }
    }

    public static void testTypesAndOwnersAreChecked() throws Exception {
        Path game = Files.createTempDirectory("cfg");
        check(message(() -> ConfiguredEnvironment.of(client(game, "lan"), "[host]\njoin = \"on\"\n"))
                .contains("must be true or false"), "type");
        check(message(() -> ConfiguredEnvironment.of(client(game, "lan"), "[command_owners]\ntp = \"spc\"\n"))
                .contains("mod:<id>"), "owner");
    }
}
