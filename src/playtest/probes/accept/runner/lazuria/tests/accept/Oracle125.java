package lazuria.tests.accept;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

/**
 * The 1.2.5 oracle: each case ({@code src/playtest/resources/oracle125/*.case}) is played on the original Minecraft 1.2.5
 * with ModLoader and Forge ({@link OracleInputs}), twice, and on Beta 1.7.3 with the bridge, by the same driver
 * ({@code scenario/NamedGame}); the traces are compared tick by tick ({@link TraceCompare}) and the verdict recorded
 * in the case ledger ({@link CaseLedger}). One game process runs at a time, started only while the machine has 12 GB
 * of memory available, and stopped when its case ends.
 *
 * <pre>
 * java src/playtest/probes/accept/MixedHostAcceptance.java oracle125 [--force] [--report-only] CASE_OR_FOLDER...
 * java src/playtest/probes/accept/MixedHostAcceptance.java oracle125 --summary TRACE...
 * </pre>
 *
 * A run with a case that diverged, was flaky or could not play ends in error, after the verdict of every case is
 * printed and recorded; {@code --report-only} ends such a run without error.
 *
 * The mods a case names ({@code mods <archive file name>...}) are looked up under {@code $ORACLE125_MODS} (folders,
 * colon separated, one level of subfolders). Inputs as {@link AcceptInputs} and {@link OracleInputs} list them. With
 * {@code $ORACLE125_ORIGINAL_ONLY} set, each case plays once on the original only, for writing a case; with
 * {@code $ORACLE125_RECOMPARE} set, a case whose bridge play is kept for the same build is compared again only.
 */
public final class Oracle125 {
    /** How many times real time both games play a case: ticks do the same, sooner ({@code $ORACLE125_SPEED}). */
    static final String SPEED = AcceptInputs.env("ORACLE125_SPEED", "5");

    private Oracle125() {
    }

    public static void main(Path root, String[] args) throws Exception {
        if (args.length > 0 && args[0].equals("--summary")) { // what a case's traces show changing
            TraceSummary.print(java.util.Arrays.stream(args).skip(1).map(Path::of).toList());
            return;
        }
        AcceptInputs in = new AcceptInputs(root);
        Runtime.getRuntime().addShutdownHook(new Thread(() -> ProcessHandle.current().descendants() // a stopped run
                .forEach(ProcessHandle::destroyForcibly))); // leaves no game of its own behind
        OracleInputs oracle = new OracleInputs(in);
        FixtureBuild fixtures = new FixtureBuild(in, oracle.home.resolve("fixtures"));
        boolean force = List.of(args).contains("--force");
        List<Path> cases = new ArrayList<>();
        for (String arg : args) {
            if (arg.startsWith("--")) {
                continue;
            }
            Path p = Path.of(arg).toAbsolutePath();
            if (Files.isDirectory(p)) {
                try (Stream<Path> walk = Files.list(p)) {
                    walk.filter(c -> c.toString().endsWith(".case")).sorted().forEach(cases::add);
                }
            } else {
                cases.add(p);
            }
        }
        int matched = 0;
        int written = 0; // $ORACLE125_ORIGINAL_ONLY: a case being written is not compared
        List<String> summary = new ArrayList<>();
        for (Path caseFile : cases) {
            String verdict;
            try {
                verdict = play(in, oracle, fixtures, caseFile, force);
            } catch (IllegalStateException failed) { // the case could not play to its end: named, the next one plays
                verdict = "FAILED";
                System.out.println("oracle125: " + caseFile.getFileName() + " FAILED: " + failed.getMessage());
            }
            matched += verdict.equals("MATCH") ? 1 : 0;
            written += verdict.equals("ORIGINAL") ? 1 : 0;
            summary.add(verdict + " " + caseFile.getFileName());
        }
        summary.forEach(line -> System.out.println("oracle125: " + line));
        System.out.println("oracle125: " + matched + " of " + cases.size() + " cases match the original");
        int unmatched = cases.size() - matched - written;
        if (unmatched > 0 && !List.of(args).contains("--report-only")) {
            throw new IllegalStateException(unmatched + " of " + cases.size()
                    + " cases do not match the original (--report-only ends such a run without error)");
        }
    }

    private static String play(AcceptInputs in, OracleInputs oracle, FixtureBuild fixtures, Path caseFile,
            boolean force) throws Exception {
        String name = caseFile.getFileName().toString().replace(".case", "");
        List<Path> mods = mods(caseFile);
        String oracleKey = CaseLedger.oracleKey(oracle.sources, caseFile, mods, oracle.home.resolve("pins.properties"));
        String bridgeKey = CaseLedger.bridgeKey(oracleKey, in.loader.resolve("dist/lazuria-loader-b1.7.3-client-0.1.0.jar"),
                fixtures.guestDriver);
        OracleBase pack = OracleBase.fromEnvironment();
        CaseLedger ledger = new CaseLedger(oracle.home, pack.name(name));
        if (!force && ledger.holds(bridgeKey)) {
            System.out.println("oracle125: " + pack.name(name) + " still matches (ledger)");
            return "MATCH";
        }
        if (System.getenv("ORACLE125_ORIGINAL_ONLY") != null) { // writing a case: the original's trace alone, once
            Path traces = originals(in, oracle, caseFile, mods, List.of("a"));
            System.out.println("oracle125: " + name + " original trace " + traces.resolve("a.txt"));
            return "ORIGINAL";
        }
        Path traces = originals(in, oracle, caseFile, mods, List.of("a", "b"));
        Path kept = oracle.home.resolve("runs/" + pack.name(name) + "/bridge/trace.txt");
        boolean reuse = System.getenv("ORACLE125_RECOMPARE") != null && bridgeKey.equals(ledger.entry.getProperty(
                "bridgeKey")) && Files.exists(kept); // the comparison changed, not what played: compare the kept trace
        Path bridgeTrace = reuse ? kept : bridge(in, fixtures, oracle, caseFile, mods, traces, pack);
        boolean inPack = !pack.tag.isEmpty();
        TraceCompare compare = new TraceCompare(traces.resolve("a.txt"), traces.resolve("b.txt"), bridgeTrace, caseFile,
                inPack);
        String verdict = compare.matches() ? "MATCH" : "DIVERGED";
        if (!compare.matches()) {
            Path again = bridge(in, fixtures, oracle, caseFile, mods, traces, pack);
            TraceCompare second = new TraceCompare(traces.resolve("a.txt"), traces.resolve("b.txt"), again, caseFile,
                    inPack);
            verdict = second.matches() ? "FLAKY" : verdict;
        }
        ledger.record(oracleKey, bridgeKey, verdict, compare);
        System.out.println("oracle125: " + pack.name(name) + " " + verdict + compare.chance());
        compare.differences.forEach(d -> System.out.println("  " + d));
        if (!compare.extras.isEmpty()) {
            System.out.println("  the pack's own data, not compared: " + String.join(", ", compare.extras));
        }
        return verdict;
    }

    /** The folder of the original's traces of the case ({@code a.txt}, {@code b.txt}), each played unless it is there. */
    static Path originals(AcceptInputs in, OracleInputs oracle, Path caseFile, List<Path> mods, List<String> runs)
            throws Exception {
        String key = CaseLedger.oracleKey(oracle.sources, caseFile, mods, oracle.home.resolve("pins.properties"));
        Path traces = oracle.home.resolve("traces/" + caseFile.getFileName().toString().replace(".case", "") + "/"
                + key.substring(0, 16));
        for (String run : runs) {
            if (!Files.exists(traces.resolve(run + ".txt"))) {
                original(in, oracle, caseFile, mods, traces, run);
            }
        }
        return traces;
    }

    /** Plays the case on the original game; its trace and configuration go to {@code traces}. */
    static void original(AcceptInputs in, OracleInputs oracle, Path caseFile, List<Path> mods, Path traces,
            String run) throws Exception {
        Path dir = oracle.home.resolve("runs/" + traces.getParent().getFileName() + "/oracle-" + run);
        MixedHost.delete(dir);
        Path game = dir.resolve(".minecraft");
        Files.createDirectories(game.resolve("mods"));
        for (Path mod : mods) {
            Files.copy(mod, game.resolve("mods").resolve(mod.getFileName()));
        }
        Files.writeString(game.resolve("options.txt"), "music:0.0\nsound:0.0\ndifficulty:0\n");
        Files.createDirectories(traces);
        Path trace = traces.resolve(run + ".txt.part");
        awaitMemory();
        Process process = oracle.start(in, dir, caseFile, trace);
        try {
            if (!process.waitFor(900, TimeUnit.SECONDS) || process.exitValue() != 0) {
                throw new IllegalStateException("the original did not play " + caseFile.getFileName() + ": "
                        + dir.resolve("oracle.log"));
            }
        } finally {
            process.descendants().forEach(ProcessHandle::destroyForcibly);
            process.destroyForcibly();
        }
        if (run.equals("a")) { // the mods' configuration, wherever a mod keeps it (buildcraft/config, redpower/redpower.cfg)
            for (String kept : List.of("config", "buildcraft", "redpower")) {
                OracleInputs.copyTree(game.resolve(kept), traces.resolve("config/" + kept));
            }
            // what the player drew is no setting: the bridge's first blueprint would be its second
            MixedHost.delete(traces.resolve("config/buildcraft/blueprints"));
            // where it played, for the bridge to play there too
            for (String line : Files.readAllLines(dir.resolve("oracle.log"), StandardCharsets.ISO_8859_1)) {
                if (line.startsWith("SCENARIO origin ")) {
                    String[] at = line.split(" ");
                    Files.writeString(traces.resolve("origin"), at[2] + "," + at[3] + "," + at[4]);
                }
            }
        }
        Files.move(trace, traces.resolve(run + ".txt"));
        Path ids = trace.resolveSibling(trace.getFileName() + ".ids"); // the numbers the trace names
        if (Files.exists(ids)) {
            Files.move(ids, traces.resolve(run + ".txt.ids"), StandardCopyOption.REPLACE_EXISTING);
        }
    }

    /**
     * Plays the case on Beta with the bridge, in the pack {@link OracleBase} names, with the original's configuration
     * (so the same ids) and wide block ids, as Forge 1.2.5 numbers blocks up to 4095, where the original played it
     * when that fits ({@code scenario.origin}); returns its trace.
     */
    private static Path bridge(AcceptInputs in, FixtureBuild fixtures, OracleInputs oracle, Path caseFile,
            List<Path> mods, Path traces, OracleBase pack) throws Exception {
        Path dir = oracle.home.resolve("runs/" + pack.name(traces.getParent().getFileName().toString()) + "/bridge");
        MixedHost.delete(dir);
        Peer client = new Peer("bridge", dir);
        pack.lay(client);
        Files.copy(in.loader.resolve("dist/lazuria-loader-b1.7.3-client-0.1.0.jar"),
                client.game.resolve("mods/lazuria-loader-b1.7.3-client-0.1.0.jar"), StandardCopyOption.REPLACE_EXISTING);
        for (Path mod : mods) {
            Files.copy(mod, client.game.resolve("mods").resolve(mod.getFileName()), StandardCopyOption.REPLACE_EXISTING);
        }
        pack.layConfig(traces.resolve("config"), client.game);
        client.writeFile("options.txt", pack.options("music:0.0\nsound:0.0\ndifficulty:0\n"));
        Path trace = dir.resolve("trace.txt");
        Path origin = traces.resolve("origin");
        List<String> properties = new ArrayList<>(List.of("-Dscenario.origin=" + (Files.exists(origin) ? Files.readString(origin)
                : ""), "-Daccept.world=oracle", "-Daccept.seed=125", "-Daccept.ticks=1000000",
                "-Daccept.player=Solo", "-Dscenario.speed=" + SPEED, "-Daccept.scenario=" + caseFile,
                "-Daccept.trace=" + trace,
                "-Daccept.driver.clientOfficial=" + fixtures.guestDriver,
                "-Daccept.driver.intermediary=" + fixtures.guestDriverIntermediary,
                "-Dlazuria.bridge125.client-jar=" + oracle.home.resolve(oracle.pins.getProperty("minecraft.file")),
                "-Dlazuria.ids.extend=on", "-Dlazuria.bridge125.beta-only="
                + (betaOnly(caseFile) ? "on" : "off"))); // off: the mods as they were made
        if (!pack.tag.isEmpty()) { // beside a pack some mods number their own (OwnNumbers)
            properties.add("-Daccept.original=" + traces.resolve("config"));
        }
        awaitMemory();
        try {
            client.start(in, pack.jvm(in), List.of(fixtures.guestBoot), properties, "lazuria.tests.accept.guest.GuestBoot",
                    client.game.toString());
            client.await("GUEST done", 900);
        } finally {
            client.stop();
        }
        return trace;
    }

    /**
     * Whether the case plays with 1.2.5's own content kept out ({@code beta-only}), as people play; each does with
     * {@code $ORACLE125_BETA_ONLY=on}.
     */
    static boolean betaOnly(Path caseFile) throws IOException {
        return AcceptInputs.env("ORACLE125_BETA_ONLY", "off").equals("on")
                || Files.readAllLines(caseFile, StandardCharsets.UTF_8).contains("beta-only");
    }

    /** The archives the case's {@code mods} line names, found under {@code $ORACLE125_MODS}. */
    static List<Path> mods(Path caseFile) throws IOException {
        List<Path> out = new ArrayList<>();
        String roots = AcceptInputs.env("ORACLE125_MODS", "local/mods125");
        for (String line : Files.readAllLines(caseFile, StandardCharsets.UTF_8)) {
            if (!line.startsWith("mods ")) {
                continue;
            }
            for (String file : line.substring(5).trim().split("\\s+")) {
                out.add(find(roots, file.replace("%20", " ")));
            }
        }
        return out;
    }

    private static Path find(String roots, String file) throws IOException {
        for (String root : roots.split(java.io.File.pathSeparator)) {
            Path dir = Path.of(root);
            try (Stream<Path> walk = Files.walk(dir, 2)) {
                for (Path p : walk.toList()) {
                    if (p.getFileName().toString().equals(file)) {
                        return p;
                    }
                }
            }
        }
        throw new IllegalStateException("no " + file + " under $ORACLE125_MODS (" + roots + ")");
    }

    /** Waits until the machine has 12 GB of memory available (the owner's limit for a game process). */
    static void awaitMemory() throws Exception {
        for (int i = 0; i < 360; i++) {
            for (String line : Files.readAllLines(Path.of("/proc/meminfo"))) {
                if (line.startsWith("MemAvailable:")
                        && Long.parseLong(line.replaceAll("\\D", "")) >= 12L * 1024 * 1024) {
                    return;
                }
            }
            Thread.sleep(10_000);
        }
        throw new IllegalStateException("less than 12 GB of memory available for an hour");
    }
}
