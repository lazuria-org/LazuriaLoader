package lazuli.loader.accept;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import javax.tools.ToolProvider;

/**
 * The original game of the 1.2.5 oracle, laid out as a player installed it in 2012, all outside git and checked
 * before anything starts (fail closed). Its descriptor, {@code $ORACLE125_HOME/pins.properties} (else
 * {@code ~/.cache/oracle125}), names each input with its SHA-256 and source: the player's Minecraft 1.2.5 client
 * JAR, ModLoader 1.2.5 and Minecraft Forge 3.3.8.152 (client). The game is the client JAR with its signature
 * removed, then ModLoader, then Forge copied over it ({@code game/minecraft-forge.jar}); the driver
 * ({@code loader/tests/oracle125/driver} and the shared scenario code of the guest driver) is compiled in Feather
 * 1.2.5 names against that game remapped to named, then remapped back to the game's official names. None of it
 * is committed or redistributed; the oracle is consulted, never copied.
 */
final class OracleInputs {
    final Path home;
    final Path game;
    final Path driver;
    /** The hash of the driver's sources as this run built them ({@link CaseLedger#sources}). */
    final String sources;
    final Properties pins = new Properties();

    OracleInputs(AcceptInputs in) throws Exception {
        home = Path.of(AcceptInputs.env("ORACLE125_HOME", System.getProperty("user.home") + "/.cache/oracle125"));
        try (InputStream file = Files.newInputStream(AcceptInputs.require(home.resolve("pins.properties"),
                "write the oracle's descriptor"))) {
            pins.load(file);
        }
        List<Path> parts = new ArrayList<>();
        for (String part : List.of("minecraft", "modloader", "forge")) {
            Path file = home.resolve(pins.getProperty(part + ".file"));
            String sha = AcceptInputs.sha256(AcceptInputs.require(file, part + ".file of the descriptor"));
            if (!sha.equals(pins.getProperty(part + ".sha256"))) {
                throw new IllegalStateException(file + " has SHA-256 " + sha + ", the descriptor pins "
                        + pins.getProperty(part + ".sha256"));
            }
            parts.add(file);
        }
        game = home.resolve("game/minecraft-forge.jar");
        if (!Files.exists(game)) {
            jarMod(parts, game);
        }
        Path named = home.resolve("named/minecraft-forge-named.jar");
        if (!Files.exists(named)) {
            remap(in, "clientOfficial", "named", game, named, game);
        }
        driver = home.resolve("driver/driver.jar");
        sources = CaseLedger.sources(in.root);
        Path classes = home.resolve("driver/classes");
        MixedHost.delete(home.resolve("driver"));
        Files.createDirectories(classes);
        List<String> javac = new ArrayList<>(List.of("--release", "8", "-nowarn", "-encoding", "UTF-8", "-proc:none",
                "-d", classes.toString(), "-cp", named.toString()));
        for (String dir : List.of("loader/tests/accept/guest/lazuli/loader/accept/guest/scenario",
                "loader/tests/oracle125/driver")) {
            try (Stream<Path> walk = Files.walk(in.root.resolve(dir))) {
                walk.filter(p -> p.toString().endsWith(".java")).map(Path::toString).sorted().forEach(javac::add);
            }
        }
        if (ToolProvider.getSystemJavaCompiler().run(null, null, null, javac.toArray(new String[0])) != 0) {
            throw new IllegalStateException("the oracle driver does not compile against the 1.2.5 game");
        }
        Path namedDriver = FixtureBuild.write(home.resolve("driver/named.jar"), FixtureBuild.tree(classes));
        remap(in, "named", "clientOfficial", namedDriver, driver, named);
    }

    /** The client JAR without its signature, then each jar-mod's entries over it, in order. */
    private static void jarMod(List<Path> parts, Path out) throws IOException {
        Map<String, byte[]> entries = new TreeMap<>();
        for (Path part : parts) {
            try (ZipInputStream zip = new ZipInputStream(Files.newInputStream(part))) {
                for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                    if (!entry.isDirectory() && !entry.getName().startsWith("META-INF/")) {
                        entries.put(entry.getName(), zip.readAllBytes());
                    }
                }
            }
        }
        FixtureBuild.write(out, entries);
    }

    private void remap(AcceptInputs in, String from, String to, Path input, Path output, Path classPath)
            throws Exception {
        Path calamus = in.dep("calamus-intermediary-gen2-1.2.5-v2.jar");
        Path feather = home.resolve(pins.getProperty("feather.file"));
        if (!AcceptInputs.sha256(feather).equals(pins.getProperty("feather.sha256"))) {
            throw new IllegalStateException(feather + " is not the pinned Feather 1.2.5 mappings");
        }
        Files.createDirectories(output.getParent());
        List<URL> urls = new ArrayList<>();
        for (String dir : List.of("classes/core", "classes/spi", "classes/launch")) {
            urls.add(in.loader.resolve(dir).toUri().toURL());
        }
        for (String jar : List.of("asm-9.10.1.jar", "asm-tree-9.10.1.jar", "asm-commons-9.10.1.jar",
                "asm-analysis-9.10.1.jar")) {
            urls.add(in.dep(jar).toUri().toURL());
        }
        String[] args = {"--tiny", calamus.toString(), feather.toString(), "--from", from, "--to", to, "--in",
            input.toString(), "--out", output.toString(), "--cp", classPath.toString()};
        try (URLClassLoader tools = new URLClassLoader(urls.toArray(new URL[0]), ClassLoader.getPlatformClassLoader())) {
            tools.loadClass("lazuli.loader.core.mapping.RemapTool").getMethod("main", String[].class)
                    .invoke(null, (Object) args);
        }
    }

    /**
     * Starts the original game in {@code dir} (its home; {@code dir/.minecraft} the game directory) with the mods
     * and configuration already laid out there, playing {@code caseFile}; returns the process, whose output goes to
     * {@code dir/oracle.log}.
     */
    Process start(AcceptInputs in, Path dir, Path caseFile, Path trace) throws IOException {
        Path lib = home.resolve("lib");
        List<Path> classPath = List.of(in.loader.resolve("dist/lazuli-loader-nullgl-0.1.0.jar"),
                home.resolve(pins.getProperty("audio.dir")), lib.resolve("lwjgl-2.9.3-unsealed.jar"), game, driver);
        List<String> command = new ArrayList<>(List.of(in.java8.toString(), "-Xmx1g", "-Djava.awt.headless=true",
                "-Duser.home=" + dir, "-Dhttp.proxyHost=127.0.0.1", "-Dhttp.proxyPort=9",
                "-Djava.library.path=" + home.resolve(pins.getProperty("natives.dir")),
                "-Dscenario.speed=" + Oracle125.SPEED, "-Doracle.case=" + caseFile, "-Doracle.trace=" + trace, "-cp",
                classPath.stream().map(Path::toString).collect(Collectors.joining(java.io.File.pathSeparator)),
                "lazuli.loader.oracle125.OracleClient"));
        ProcessBuilder builder = new ProcessBuilder(command).directory(dir.toFile()).redirectErrorStream(true)
                .redirectOutput(dir.resolve("oracle.log").toFile());
        builder.environment().put("ALSOFT_DRIVERS", "null");
        builder.environment().remove("DISPLAY");
        return builder.start();
    }

    static void copyTree(Path from, Path to) throws IOException {
        if (!Files.isDirectory(from)) {
            return;
        }
        try (Stream<Path> walk = Files.walk(from)) {
            for (Path p : walk.toList()) {
                Path dest = to.resolve(from.relativize(p).toString());
                if (Files.isDirectory(p)) {
                    Files.createDirectories(dest);
                } else {
                    try (OutputStream out = Files.newOutputStream(dest)) {
                        Files.copy(p, out);
                    }
                }
            }
        }
    }
}
