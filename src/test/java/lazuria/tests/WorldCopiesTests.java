package lazuria.tests;

import static lazuria.tests.SameModTests.check;
import static lazuria.tests.SameModTests.pack;
import static lazuria.tests.SameModTests.prefer;
import static lazuria.tests.SameModTests.zip;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import lazuria.launch.Resolve;
import lazuria.launch.worlds.WorldCopies;

/** The copies of shared mods a world names in its own folder, and what a launch makes of it (docs/resolver/same-mod.md). */
public final class WorldCopiesTests {
    private static final String CARRIED = "lazuria.resolve.copies";

    private WorldCopiesTests() {
    }

    /** A pack with IC2 twice, and a world whose content speaks for the classic copy: its number and its machine. */
    private static Path classicWorld() throws IOException {
        Path game = pack();
        zip(game.resolve("ic2.zip"), "mod_IC2.class", SameModWorldTests.classWith("Macerator"));
        Files.createDirectories(game.resolve("config"));
        Files.write(game.resolve("config/IDResolverknownIDs.properties"), "ItemID.ic2.ItemIC2|mod_IC2|30000=30000\n"
                .getBytes(StandardCharsets.ISO_8859_1));
        Path world = Files.createDirectories(game.resolve("saves/world"));
        SameModWorldTests.level(world, "\u0001\u0000\u0004Size\u0001".getBytes(StandardCharsets.ISO_8859_1));
        Files.createDirectories(world.resolve("players"));
        SameModWorldTests.gzip(world.resolve("players/a.dat"), ("\u0002\u0000\u0002id" + (char) (30000 >> 8)
                + (char) (30000 & 255) + "\u0008\u0000\u0002id\u0000\u0009Macerator").getBytes(StandardCharsets.ISO_8859_1));
        return game;
    }

    private static void says(Path game, String text) throws IOException {
        Path file = game.resolve("saves/world/data/lazuria-copies.txt");
        Files.createDirectories(file.getParent());
        Files.write(file, text.getBytes(StandardCharsets.UTF_8));
    }

    private static String plan(Path game) throws Exception {
        return Resolve.plan(game, false).report("f");
    }

    /** A classic world with no file is asked about as before: the number and the machine are the classic copy's. */
    public static void testAClassicWorldWithoutAFileIsStillAskedAbout() throws Exception {
        Path game = classicWorld();
        prefer(game, "ic2 = \"1.2.5\"");
        check(plan(game).contains("refused mods.same-mod-world ic2: saves/world holds ic2's classic copy's content"
                + " (id Macerator, item 30000 (claimed))"), plan(game));
    }

    /** The file alone judges its world: it agrees with the choice, and nothing in the content refuses the launch. */
    public static void testAWorldsOwnFileAgreesWhateverItHolds() throws Exception {
        Path game = classicWorld();
        says(game, "# a comment\nic2 bridge-1.2.5\n");
        prefer(game, "ic2 = \"1.2.5\"");
        String report = plan(game);
        check(report.endsWith("0 unresolved\n") && !report.contains("same-mod-world"), report);
        Files.delete(game.resolve("lazuria.toml"));
        report = plan(game);
        check(report.contains("the bridge-1.2.5 copy, settled by the world saves/world") && report.contains(
                "(data/lazuria-copies.txt)") && report.endsWith("0 unresolved\n"), report);
    }

    /**
     * IC2 was shared only after the world was last opened: its file has a line for another mod and none for IC2, whose
     * content is asked as without a file. The mod with a line is judged by the line alone, whatever the world holds.
     */
    public static void testAModWithoutALineIsJudgedByTheContent() throws Exception {
        Path game = classicWorld();
        zip(game.resolve("aether.zip"), "mod_Aether.class", SameModWorldTests.classWith("Swet"));
        zip(game.resolve("mods/aether-125.zip"), "mod_Aether.class", "getVersion load");
        Files.write(game.resolve("jarmods.list"), "ic2.zip\naether.zip\n".getBytes(StandardCharsets.UTF_8));
        Path world = game.resolve("saves/world");
        SameModWorldTests.gzip(world.resolve("players/b.dat"), "\u0008\u0000\u0002id\u0000\u0004Swet".getBytes(
                StandardCharsets.ISO_8859_1));
        prefer(game, "ic2 = \"1.2.5\"\naether = \"1.2.5\"");
        check(plan(game).contains("refused mods.same-mod-world aether: saves/world holds aether's classic"), plan(game));
        says(game, "aether bridge-1.2.5\n");
        String report = plan(game);
        check(report.contains("refused mods.same-mod-world ic2: saves/world holds ic2's classic copy's content")
                && !report.contains("refused mods.same-mod-world aether"), report);
        prefer(game, "ic2 = \"classic\"\naether = \"1.2.5\"");
        check(plan(game).endsWith("0 unresolved\n"), plan(game));
    }

    /** The file names another copy than the choice: the launch is refused, naming the file and the line that keeps it. */
    public static void testAWorldsOwnFileRefusesAnotherChoice() throws Exception {
        Path game = classicWorld();
        says(game, "ic2 bridge-1.2.5\n");
        prefer(game, "ic2 = \"classic\"");
        check(plan(game).contains("refused mods.same-mod-world ic2: saves/world holds ic2's bridge-1.2.5 copy's content"
                + " (data/lazuria-copies.txt), which [mods.prefer] ic2 = \"classic\" does not load; keep that copy with"
                + " [mods.prefer] ic2 = \"1.2.5\""), plan(game));
    }

    /** A file that is broken, or names a mod or an ecosystem not known here, counts as none. */
    public static void testAFileNotUnderstoodCountsAsNone() throws Exception {
        for (String text : new String[] {"", "# only a comment\n", "ic2\n", "ic2 forge\n", "nomod bridge-1.2.5\n",
            "ic2 bridge-1.2.5\nic2 classic\n", "ic2 bridge-1.2.5\n\u0000\u0001\n"}) {
            Path game = classicWorld();
            says(game, text);
            prefer(game, "ic2 = \"1.2.5\"");
            check(plan(game).contains("refused mods.same-mod-world ic2: saves/world holds ic2's classic"), text + plan(game));
        }
    }

    /** Opening a world writes the launch's copies, each time anew; a launch with no shared mod takes the file away. */
    public static void testOpeningAWorldWritesItsCopies() throws Exception {
        Path world = Files.createTempDirectory("copies").resolve("saves/world");
        Path file = world.resolve("data/lazuria-copies.txt");
        String before = System.getProperty(CARRIED);
        try {
            System.clearProperty(CARRIED);
            WorldCopies.opened(world.toFile());
            check(!Files.exists(file), "a game started without a plan writes nothing");
            for (String copies : new String[] {"ic2 bridge-1.2.5\nredpower classic\n", "ic2 classic\n"}) {
                System.setProperty(CARRIED, copies);
                WorldCopies.opened(world.toFile());
                String text = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
                check(text.startsWith("# ") && text.endsWith("same-mod.md)\n" + copies), text);
            }
            System.setProperty(CARRIED, "");
            WorldCopies.opened(world.toFile());
            check(!Files.exists(file), "no shared mod, no file");
        } finally {
            if (before == null) {
                System.clearProperty(CARRIED);
            } else {
                System.setProperty(CARRIED, before);
            }
        }
    }
}
