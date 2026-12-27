package lazuria.tests.accept.audit;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

/**
 * Runs the StationAPI audit ({@link AuditGame}) in a JVM of its own and lists what fails. Inputs, all
 * outside git and checked first (fail closed):
 *
 * <ul>
 *   <li>the loader build in {@code target/loader} and the pinned dependencies ({@code $LAZURIA_LOADER_DEPS});
 *   <li>the official client JAR ({@code $LAZURIA_GAME_JARS}, else {@code local/game});
 *   <li>StationAPI's folder ({@code $LAZURIA_STATIONAPI}, else {@code local/stationapi}): {@code mods/} holds
 *       StationAPI and the mods to audit with it (a set Fabric accepts), {@code libs/} Babric's instance
 *       libraries, and {@code intermediary-upstream-b1.7.3-v2.jar} Babric's mappings;
 *   <li>the jar-mods: a {@code jarmods.list} (paths relative to its folder, in MultiMC's order), or a
 *       folder holding ModLoaderMp, ModLoader and Forge 1.0.7 (found by SHA-256, used in that order), or
 *       none, for StationAPI alone.
 * </ul>
 *
 * <p>With jar-mods the game runs twice, without them first, and an injector that applies fewer times
 * with them is a failure too ({@link Injections}). The JVM is this one's (StationAPI needs Java 17).
 * Each failure is printed and written to
 * {@code target/loader/accept/stationapi-audit.tsv}; the return value is their number.
 */
public final class AuditRun {
    private static final Map<String, String> CLASSIC = new LinkedHashMap<>();

    static {
        CLASSIC.put("mlmp", "69dc20ce6cb578e0101471ea9a4e270a45f7f771cc46fcbab993bef7e9da4e23");
        CLASSIC.put("modloader", "78bc1107a2ae78334d1086c7f372601c141b53345f23ce73931ef318df5cf83e");
        CLASSIC.put("forge", "4593856b151f2ee342d0a072762d081b029021f3c503e75af1159ac787298d4e");
    }

    private AuditRun() {
    }

    public static int main(Path root, String[] args) throws Exception {
        Path loader = need(root.resolve("target/loader"), "run: java build/Build.java check");
        Path deps = Path.of(env("LAZURIA_LOADER_DEPS", root.resolve("local/loader-deps").toString()));
        Path client = need(Path.of(env("LAZURIA_GAME_JARS", root.resolve("local/game").toString()))
                .resolve("minecraft-b1.7.3-client.jar"), "set LAZURIA_GAME_JARS to the folder of the official JARs");
        Path station = need(Path.of(env("LAZURIA_STATIONAPI", root.resolve("local/stationapi").toString())),
                "set LAZURIA_STATIONAPI to the folder of StationAPI's mods");
        List<Path> jarMods = jarMods(args);
        Path run = play(loader, deps, client, station, jarMods, "audit-run");
        List<String> silent = new ArrayList<>();
        if (!jarMods.isEmpty()) {
            Path base = play(loader, deps, client, station, List.of(), "audit-base");
            silent = Injections.silent(Injections.count(base.resolve(".mixin.out/class")),
                    Injections.count(run.resolve(".mixin.out/class")));
        }
        return report(run.resolve("audit.log"), silent, loader.resolve("accept/stationapi-audit.tsv"));
    }

    /** Runs the audit's game over the jar-mods in {@code target/loader/accept/NAME}; returns that folder. */
    private static Path play(Path loader, Path deps, Path client, Path station, List<Path> jarMods, String name)
            throws Exception {
        Path run = loader.resolve("accept/" + name);
        deleteTree(run);
        Path game = run.resolve(".minecraft");
        Files.createDirectories(game.resolve("mods"));
        Files.createDirectories(game.resolve("jarmods"));
        Path mods = need(station.resolve("mods"), "put the StationAPI mods to audit in " + station.resolve("mods"));
        try (Stream<Path> files = Files.list(mods)) {
            for (Path file : files.filter(f -> f.toString().endsWith(".jar")).sorted().toList()) {
                Files.copy(file, game.resolve("mods").resolve(file.getFileName()));
            }
        }
        Files.copy(need(station.resolve("intermediary-upstream-b1.7.3-v2.jar"), "put Babric's mappings in " + station),
                game.resolve("intermediary-upstream-b1.7.3-v2.jar"));
        Files.copy(loader.resolve("dist/lazuria-loader-b1.7.3-client-0.1.0.jar"),
                game.resolve("mods/lazuria-loader-b1.7.3-client-0.1.0.jar"));
        StringBuilder list = new StringBuilder();
        for (Path jarMod : jarMods) {
            Files.copy(jarMod, game.resolve("jarmods/" + jarMod.getFileName()));
            list.append("jarmods/").append(jarMod.getFileName()).append('\n');
        }
        Files.writeString(game.resolve("jarmods.list"), list.toString());
        Path classes = loader.resolve("accept/audit");
        Path mixin = MixinPatch.write(need(deps.resolve("sponge-mixin-0.17.3+mixin.0.8.7.jar"), "run: java "
                + "build/Build.java fetch"), Map.of("lazuria/tests/accept/audit/AuditLog.class", Files.readAllBytes(
                classes.resolve("lazuria/tests/accept/audit/AuditLog.class"))), run.resolve("mixin-audit.jar"));
        List<String> classPath = new ArrayList<>(List.of(classes.toString()));
        try (Stream<Path> libs = Files.list(need(station.resolve("libs"), "put Babric's libraries in "
                + station.resolve("libs")))) {
            libs.filter(f -> f.toString().endsWith(".jar")).sorted().forEach(f -> classPath.add(f.toString()));
        }
        for (String jar : List.of("fabric-loader-0.19.3.jar", "asm-9.10.1.jar", "asm-analysis-9.10.1.jar",
                "asm-commons-9.10.1.jar", "asm-tree-9.10.1.jar", "asm-util-9.10.1.jar")) {
            classPath.add(need(deps.resolve(jar), "run: java build/Build.java fetch").toString());
        }
        classPath.addAll(List.of(mixin.toString(), deps.resolve("calamus-intermediary-gen2-b1.7.3-v2.jar").toString(),
                loader.resolve("dist/lazuria-loader-launch-0.1.0.jar").toString(),
                deps.resolve("lwjgl-2.9.3.jar").toString(), client.toString()));
        Path log = run.resolve("audit.log");
        Process process = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-Xmx2g", "-Djava.awt.headless=true", "-Duser.home=" + run, "-Dfabric.gameVersion=b1.7.3",
                "-Dlazuria.launch.unplanned=true", "-Dmixin.debug.export=true",
                "--add-opens", "java.base/java.net=ALL-UNNAMED", "-cp", String.join(java.io.File.pathSeparator, classPath),
                "lazuria.tests.accept.audit.AuditGame", game.toString()).directory(run.toFile()).redirectErrorStream(true)
                .redirectOutput(log.toFile()).start();
        if (!process.waitFor(10, TimeUnit.MINUTES)) {
            process.descendants().forEach(ProcessHandle::destroyForcibly);
            process.destroyForcibly();
            throw new IllegalStateException("the audit did not end in 10 minutes: " + log);
        }
        return run;
    }

    /** Prints and writes the failures of the run's log; fails when the run did not finish. */
    private static int report(Path log, List<String> silent, Path tsv) throws IOException {
        List<String> failures = new ArrayList<>();
        String done = null;
        for (String line : Files.readAllLines(log, StandardCharsets.ISO_8859_1)) {
            if (line.startsWith("AUDIT\tdone\t")) {
                done = line.substring(11);
            } else if (line.startsWith("AUDIT\t")) {
                failures.add(line.substring(6));
            }
        }
        if (done == null) {
            throw new IllegalStateException("the audit did not finish: " + log);
        }
        failures.addAll(silent);
        Files.write(tsv, failures, StandardCharsets.UTF_8);
        failures.forEach(f -> System.out.println(f.replace('\t', ' ')));
        System.out.println("stationapi audit: " + failures.size() + " failing (" + done.replace('\t', ' ') + "); " + tsv);
        return failures.size();
    }

    private static List<Path> jarMods(String[] args) throws IOException {
        List<Path> out = new ArrayList<>();
        if (args.length == 0) {
            return out;
        }
        Path given = need(Path.of(args[0]).toAbsolutePath(), "no such jar-mods list or folder");
        if (!Files.isDirectory(given)) {
            for (String line : Files.readAllLines(given, StandardCharsets.UTF_8)) {
                if (!line.isBlank() && !line.startsWith("#")) {
                    out.add(need(given.getParent().resolve(line.trim()), "listed in " + given));
                }
            }
            return out;
        }
        Map<String, Path> found = new LinkedHashMap<>();
        try (Stream<Path> files = Files.list(given)) {
            for (Path file : files.filter(Files::isRegularFile).sorted().toList()) {
                String sha = sha256(file);
                CLASSIC.forEach((name, pinned) -> found.put(name, pinned.equals(sha) ? file : found.get(name)));
            }
        }
        for (String name : CLASSIC.keySet()) {
            out.add(need(found.get(name) == null ? given.resolve(name + "-missing") : found.get(name), given
                    + " holds no " + name + " archive with SHA-256 " + CLASSIC.get(name)));
        }
        return out;
    }

    private static Path need(Path path, String hint) {
        if (!Files.exists(path)) {
            throw new IllegalStateException("missing " + path + " (" + hint + ")");
        }
        return path;
    }

    private static String sha256(Path file) throws IOException {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(file)));
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException(error);
        }
    }

    private static void deleteTree(Path dir) throws IOException {
        if (Files.exists(dir)) {
            try (Stream<Path> walk = Files.walk(dir)) {
                for (Path path : walk.sorted(java.util.Comparator.reverseOrder()).toList()) {
                    Files.delete(path);
                }
            }
        }
    }

    private static String env(String name, String fallback) {
        String value = System.getenv(name);
        return value == null || value.isEmpty() ? fallback : value;
    }
}
