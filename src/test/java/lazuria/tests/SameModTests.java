package lazuria.tests;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import lazuria.launch.Resolve;

/** The same mod in two ecosystems runs once, the copy someone settled (docs/resolver/same-mod.md, "The same mod"). */
public final class SameModTests {
    private SameModTests() {
    }

    /** A classic jar-mod and a 1.2.5 archive with one mod class, no choice and no world: the launch is refused. */
    public static void testNoCopyOfAModWinsByDefault() throws Exception {
        Path game = pack();
        Resolve plan = Resolve.plan(game, false);
        String report = plan.report("f");
        check(report.contains("refused mods.same-mod-unsettled ic2: one mod in bridge-1.2.5 and classic, and no saved"
                + " world holds content of any copy; choose the copy in lazuria.toml: [mods.prefer] ic2 = \"1.2.5\" runs"
                + " mods/ic2-125.zip (bridge-1.2.5, mod class mod_IC2), leaves out ic2.zip; [mods.prefer] ic2 ="
                + " \"classic\" runs ic2.zip (classic, mod class mod_IC2), leaves out mods/ic2-125.zip\n"), report);
        check(report.contains("fix mods.same-mod-unsettled ic2: [mods.prefer] ic2 = \"classic\"\n"), report);
        check(report.contains("evidence mods.same-mod ic2: ic2.zip (classic, mod class mod_IC2)"), report);
        check(report.endsWith("1 unresolved\n") && plan.blocked(game).isEmpty(), report);
        plan.write(game);
        String json = new String(Files.readAllBytes(game.resolve(Resolve.PLAN)), StandardCharsets.UTF_8);
        check(json.contains("\"code\":\"mods.same-mod-unsettled\",\"subject\":\"ic2\"") && json.contains(
                "\"claims\":\"ic2.zip mods/ic2-125.zip\",\"fixes\":[\"[mods.prefer]\\nic2 = \\\"1.2.5\\\"\","
                + "\"[mods.prefer]\\nic2 = \\\"classic\\\"\"]"), json);
        check(json.contains("{\"copy\":\"classic\",\"fix\":\"[mods.prefer]\\nic2 = \\\"classic\\\"\",\"runs\":[\"ic2.zip\"]"),
                json);
        check(json.contains("\"names\":{\"ic2.zip\":\"ic2\",\"mods/ic2-125.zip\":\"IC2\",\"mods/walls.jar\":\"walls\"}"), json);
        try {
            plan.refuseIds();
            throw new AssertionError("an unsettled mod started");
        } catch (IllegalStateException refused) {
            check(refused.getMessage().startsWith("mods.same-mod-unsettled ic2: one mod in"), refused.getMessage());
        }
    }

    /** {@code [mods.prefer]} keeps the copy the player names; a name with no copy there is refused. */
    public static void testThePlayerChoosesTheCopy() throws Exception {
        Path game = pack();
        prefer(game, "ic2 = \"classic\"");
        Resolve plan = Resolve.plan(game, false);
        String report = plan.report("f");
        check(report.contains("conflict mods.same-mod ic2: one mod in classic and bridge-1.2.5: the classic copy runs"
                + " -> kept ic2.zip; not loaded: mods/ic2-125.zip (settled by [mods.prefer])"), report);
        check(plan.blocked(game).contains(game.resolve("mods/ic2-125.zip").toAbsolutePath().normalize()),
                "the 1.2.5 copy is loaded");
        check(plan.agreement().contains("plan conflict mods.same-mod ic2: one mod in classic and bridge-1.2.5: the"
                + " classic copy runs\n"), plan.agreement());
        check(plan.copies().equals(java.util.Collections.singletonMap("ic2", "classic")), plan.copies().toString());
        plan.write(game);
        String json = new String(Files.readAllBytes(game.resolve(Resolve.PLAN)), StandardCharsets.UTF_8);
        check(json.contains("\"same_mod\":{\"blocked\":{\"mods/ic2-125.zip\":\"ic2\"}"), json);
        prefer(game, "ic2 = \"1.2.5\"");
        report = Resolve.plan(game, false).report("f");
        check(report.contains("the bridge-1.2.5 copy runs -> kept mods/ic2-125.zip; not loaded: ic2.zip"), report);
        prefer(game, "ic2 = \"stationapi\"");
        report = Resolve.plan(game, false).report("f");
        check(report.contains("refused mods.prefer ic2: [mods.prefer] names stationapi") && report.endsWith(
                "1 unresolved\n"), report);
    }

    /** Two archives of one ecosystem with one Fabric id: refused with a fix per version, then the chosen one runs. */
    public static void testOneModTwiceInOneEcosystemIsChosenByVersion() throws Exception {
        Path game = pack();
        zip(game.resolve("mods/menu-a.jar"), "fabric.mod.json", "{\"id\":\"modmenu\",\"version\":\"1.1.1\"}");
        zip(game.resolve("mods/menu-b.jar"), "fabric.mod.json", "{\"id\":\"modmenu\",\"version\":\"1.8.5\"}");
        prefer(game, "ic2 = \"classic\"");
        String report = Resolve.plan(game, false).report("f");
        check(report.contains("refused mods.same-mod-unsettled modmenu: one mod twice in stationapi")
                && report.contains("fix mods.same-mod-unsettled modmenu: [mods.prefer] modmenu = \"1.8.5\""), report);
        prefer(game, "ic2 = \"classic\"\nmodmenu = \"1.8.5\"");
        Resolve plan = Resolve.plan(game, false);
        report = plan.report("f");
        check(report.contains("conflict mods.same-mod modmenu: one mod in stationapi twice: the 1.8.5 copy runs -> kept"
                + " mods/menu-b.jar; not loaded: mods/menu-a.jar (settled by [mods.prefer])"), report);
        check(plan.blocked(game).contains(game.resolve("mods/menu-a.jar").toAbsolutePath().normalize()), "a runs");
        prefer(game, "ic2 = \"classic\"\nmodmenu = \"2.0\"");
        report = Resolve.plan(game, false).report("f");
        check(report.contains("refused mods.prefer modmenu: [mods.prefer] names modmenu 2.0"), report);
    }

    public static void testOneFabricIdTwiceWithoutOtherEcosystems() throws Exception {
        for (String requirement : new String[] {"", ",\"depends\":{\"stationapi\":\"*\"}"}) {
            Path game = Files.createTempDirectory("copies");
            Files.createDirectories(game.resolve("mods"));
            Path old = game.resolve("mods/old.jar");
            zip(old, "fabric.mod.json", "{\"id\":\"bench\",\"version\":\"1\"" + requirement + "}");
            check(Resolve.plan(game, false).identity(), "one copy changes nothing");
            zip(game.resolve("mods/new.jar"), "fabric.mod.json", "{\"id\":\"bench\",\"version\":\"2\"" + requirement + "}");
            String refused = Resolve.plan(game, false).report("f");
            check(refused.contains("refused mods.same-mod-unsettled bench"), refused);
            prefer(game, "bench = \"2\"");
            Resolve chosen = Resolve.plan(game, false);
            check(!chosen.identity() && chosen.blocked(game).equals(java.util.Collections.singletonList(old)),
                    chosen.report("f"));
            check(chosen.agreement().contains("plan conflict mods.same-mod bench: one mod in stationapi twice: the 2 copy runs"),
                    chosen.agreement());
        }
    }

    /** A Fabric mod named by a curated alias, and the mod that requires it, leave with it; a choice names both. */
    public static void testAModThatRequiresABlockedCopyLeavesWithIt() throws Exception {
        Path game = pack();
        zip(game.resolve("aether.zip"), "mod_Aether.class", "");
        Files.write(game.resolve("jarmods.list"), "ic2.zip\naether.zip\n".getBytes(StandardCharsets.UTF_8));
        zip(game.resolve("mods/aether-stapi.jar"), "fabric.mod.json",
                "{\"id\":\"aether\",\"name\":\"Aether\",\"depends\":{\"stationapi\":\"*\"}}");
        zip(game.resolve("mods/aetherex.jar"), "fabric.mod.json",
                "{\"id\":\"aetherex\",\"depends\":{\"stationapi\":\"*\",\"aether\":\"*\"}}");
        prefer(game, "ic2 = \"classic\"");
        String report = Resolve.plan(game, false).report("f");
        check(report.contains("[mods.prefer] aether = \"classic\" runs aether.zip (classic, mod class mod_Aether),"
                + " leaves out mods/aether-stapi.jar and with it mods/aetherex.jar; [mods.prefer] aether ="
                + " \"stationapi\" runs mods/aether-stapi.jar"), report);
        prefer(game, "ic2 = \"classic\"\naether = \"classic\"");
        report = Resolve.plan(game, false).report("f");
        check(report.contains("not loaded: mods/aether-stapi.jar"), report);
        check(report.contains("conflict mods.same-mod aetherex: requires aether, which is not loaded -> not loaded:"
                + " mods/aetherex.jar"), report);
        check(report.endsWith("0 unresolved\n"), report);
        Resolve plan = Resolve.plan(game, false);
        plan.write(game);
        String json = new String(Files.readAllBytes(game.resolve(Resolve.PLAN)), StandardCharsets.UTF_8);
        check(json.contains("\"resolution\":\"not loaded: mods/aetherex.jar\",\"category\":\"clash\",\"blocked_by\":"
                + "[\"mods/aether-stapi.jar\"]}") && json.contains("\"category\":\"arrangement\""), json);
        check(json.contains("\"copy\":\"classic\",\"settled_by\":\"[mods.prefer]\",\"kept\":[\"aether.zip\"]"), json);
    }

    /** A client that joins hosts runs the copy its host runs; with no host to ask, it is refused as any other. */
    public static void testAJoiningClientFollowsItsHost() throws Exception {
        Path game = pack();
        Files.write(game.resolve("lazuria.toml"), "[host]\njoin = true\n".getBytes(StandardCharsets.UTF_8));
        Resolve plan = Resolve.plan(game, false);
        check(plan.report("f").contains("refused mods.same-mod-unsettled ic2"), plan.report("f"));
        Files.write(game.resolve("resolver-host-plan.txt"), "ic2 classic\n".getBytes(StandardCharsets.UTF_8));
        plan = Resolve.plan(game, false);
        check(plan.agreement().contains("plan conflict mods.same-mod ic2: one mod in classic and bridge-1.2.5: the"
                + " classic copy runs\n"), plan.agreement());
        check(plan.report("f").contains("settled mods.same-mod ic2: the classic copy, settled by the host"),
                plan.report("f"));
    }

    /** The curated renames: a StationAPI port named apart from its classic mod is the same mod. */
    public static void testACuratedPortIsTheSameMod() throws Exception {
        Path game = Files.createTempDirectory("samemod");
        zip(game.resolve("arrows.zip"), "mod_Arrows.class", "");
        Files.write(game.resolve("jarmods.list"), "arrows.zip\n".getBytes(StandardCharsets.UTF_8));
        Files.createDirectories(game.resolve("mods"));
        zip(game.resolve("mods/elementalarrows.jar"), "fabric.mod.json",
                "{\"id\":\"elementalarrows\",\"name\":\"Elemental Arrows\",\"depends\":{\"stationapi\":\"*\"}}");
        String report = Resolve.plan(game, false).report("f");
        check(report.contains("refused mods.same-mod-unsettled arrows"), report);
        prefer(game, "arrows = \"classic\"");
        report = Resolve.plan(game, false).report("f");
        check(report.contains("conflict mods.same-mod arrows") && report.contains("0 unresolved"), report);
    }

    static void prefer(Path game, String lines) throws IOException {
        Files.write(game.resolve("lazuria.toml"), ("[mods.prefer]\n" + lines + "\n").getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Rule {@code mods.copy-files}: each copy keeps its own files as alone. The report and the JSON name each copy's
     * folder, the 1.2.5 copy's is era125/ and the launch hands its archive to the bridge; a pack alone has none.
     */
    public static void testEachCopyKeepsItsFilesAsAlone() throws Exception {
        Path game = pack();
        prefer(game, "ic2 = \"1.2.5\"");
        Resolve plan = Resolve.plan(game, false);
        String report = plan.report("f");
        check(report.contains("files mods.copy-files ic2 ic2.zip (classic): the game folder, as alone\n")
                && report.contains("files mods.copy-files ic2 mods/ic2-125.zip (bridge-1.2.5): era125/ (as alone, its"
                + " game folder)\n"), report);
        plan.write(game);
        String json = new String(Files.readAllBytes(game.resolve(Resolve.PLAN)), StandardCharsets.UTF_8);
        check(json.contains("\"files\":{\"ic2\":[{\"archive\":\"ic2.zip\",\"copy\":\"classic\",\"folder\":\".\"},"
                + "{\"archive\":\"mods/ic2-125.zip\",\"copy\":\"bridge-1.2.5\",\"folder\":\"era125\"}]}"), json);
        lazuria.launch.ResolveFolders.carry(game, plan);
        String own = System.getProperty("lazuria.resolve.own-folders");
        check(game.resolve("mods/ic2-125.zip").toAbsolutePath().normalize().toString().equals(own), own);
        Path alone = Files.createTempDirectory("samemod");
        Files.createDirectories(alone.resolve("mods"));
        zip(alone.resolve("mods/ic2-125.zip"), "mod_IC2.class", "getVersion load");
        Resolve single = Resolve.plan(alone, false);
        check(!single.report("f").contains("files ") && single.identity(), single.report("f"));
        lazuria.launch.ResolveFolders.carry(alone, single);
        check(System.getProperty("lazuria.resolve.own-folders") == null, "a pack alone keeps the game folder");
    }

    /** IC2 as a jar-mod, IC2 1.2.5 in mods/ and a StationAPI mod. */
    static Path pack() throws IOException {
        Path game = Files.createTempDirectory("samemod");
        zip(game.resolve("ic2.zip"), "mod_IC2.class", "");
        Files.write(game.resolve("jarmods.list"), "ic2.zip\n".getBytes(StandardCharsets.UTF_8));
        Files.createDirectories(game.resolve("mods"));
        zip(game.resolve("mods/ic2-125.zip"), "mod_IC2.class", "getVersion load");
        zip(game.resolve("mods/walls.jar"), "fabric.mod.json", "{\"id\":\"walls\",\"depends\":{\"stationapi\":\"*\"}}");
        return game;
    }

    static void zip(Path path, String entry, String body) throws IOException {
        zip(path, entry, body.equals("getVersion load") ? lazuria.launch.ModEntryTests.entry(entry.replace(".class", ""), true)
                : body.getBytes(StandardCharsets.ISO_8859_1));
    }

    static void zip(Path path, String entry, byte[] body) throws IOException {
        try (OutputStream file = Files.newOutputStream(path); ZipOutputStream zip = new ZipOutputStream(file)) {
            zip.putNextEntry(new ZipEntry(entry));
            zip.write(body);
            zip.closeEntry();
        }
    }

    static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
