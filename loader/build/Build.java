import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import javax.tools.JavaCompiler;
import javax.tools.ToolProvider;

/**
 * Builds the Java lazuli-loader: {@code java loader/build/Build.java fetch|check}. {@code fetch}
 * downloads the pinned dependencies; {@code check} (offline) generates the hook code, compiles every
 * module to Java 8 bytecode with warnings as errors, runs the tests and writes the loader
 * archives, the dedicated host's null-GL LWJGL and the installer to {@code target/loader/dist/}.
 * Missing inputs fail closed.
 */
public final class Build {
    private static final String VERSION = "0.1.0";
    private static final List<String> JAVAC = Arrays.asList("--release", "8", "-encoding", "UTF-8",
            "-Xlint:all,-options", "-Werror", "-implicit:none", "-proc:none");
    private final Path root = Paths.get("").toAbsolutePath();
    private final Path out = root.resolve("target/loader");
    private final Map<String, String[]> deps = new LinkedHashMap<>();
    private final Path depDir;
    private final Path gameDir;

    private Build() throws IOException {
        for (String line : Files.readAllLines(root.resolve("loader/deps.properties"), StandardCharsets.UTF_8)) {
            if (!line.startsWith("#") && line.contains("=")) {
                deps.put(line.substring(0, line.indexOf('=')), line.substring(line.indexOf('=') + 1).split(" "));
            }
        }
        depDir = Paths.get(env("LAZULI_LOADER_DEPS", root.resolve("local/loader-deps").toString()));
        gameDir = Paths.get(env("LAZULI_GAME_JARS", root.resolve("local/game").toString()));
    }

    public static void main(String[] args) throws Exception {
        Build build = new Build();
        switch (args.length == 0 ? "check" : args[0]) {
            case "fetch" -> build.fetch();
            case "check" -> build.check();
            default -> throw new IllegalArgumentException("usage: java loader/build/Build.java fetch|check");
        }
    }

    private void fetch() throws Exception {
        Files.createDirectories(depDir);
        for (Map.Entry<String, String[]> dep : deps.entrySet()) {
            String[] d = dep.getValue();
            Path file = depDir.resolve(d[0]);
            if (d[2].equals("-") || (Files.isRegularFile(file) && sha256(file).equals(d[1]))) {
                continue;
            }
            Path partial = depDir.resolve(d[0] + ".part");
            try (InputStream in = java.net.URI.create(d[2]).toURL().openStream()) {
                Files.copy(in, partial, StandardCopyOption.REPLACE_EXISTING);
            }
            if (!sha256(partial).equals(d[1])) {
                throw new IOException(d[2] + " does not hash to " + d[1]);
            }
            Files.move(partial, file, StandardCopyOption.REPLACE_EXISTING);
            System.out.println("fetched " + d[0]);
        }
    }

    private Path dep(String name) throws Exception {
        String[] d = deps.get(name);
        Path file = (d[2].equals("-") ? gameDir : depDir).resolve(d[0]);
        if (!Files.isRegularFile(file) || !sha256(file).equals(d[1])) {
            throw new IOException(file + " is missing or does not hash to " + d[1] + (d[2].equals("-")
                    ? " (set LAZULI_GAME_JARS to the official JARs)" : " (run: java loader/build/Build.java fetch)"));
        }
        return file;
    }

    private void check() throws Exception {
        List<Path> asm = Arrays.asList(dep("asm"), dep("asm-tree"), dep("asm-commons"), dep("asm-analysis"));
        Path spi = compile("spi", new ArrayList<>(), "loader/spi/src");
        Path launch = compile("launch", new ArrayList<>(), "loader/launch/src");
        // the same-mod rule's curated names: per-mod knowledge, kept with the mod patches
        Files.copy(root.resolve("loader/mod-patches/samemod/same-mod.txt"),
                launch.resolve("lazuli/loader/launch/same-mod.txt"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        Path stationLaunch = compile("stationapi-launch", cp(launch), "loader/adapters/stationapi/launch");
        Path core = compile("core", cp(asm, spi, launch), "loader/core/src");
        Path idl = compile("idl", cp(asm, spi, core), "loader/idl/src");
        List<Path> tools = cp(asm, spi, launch, core, idl);
        Map<String, Path> named = new TreeMap<>();
        Map<String, Path> inter = new TreeMap<>();
        for (String side : Arrays.asList("server", "client")) {
            String ns = side + "Official";
            Path game = dep("game-" + side);
            named.put(side, out.resolve("game/" + side + "-named.jar"));
            inter.put(side, out.resolve("game/" + side + "-intermediary.jar"));
            run(tools, "lazuli.loader.core.mapping.RemapTool", "--tiny", dep("calamus").toString(),
                    dep("feather").toString(), "--from", ns, "--to", "named", "--in", game.toString(), "--out",
                    named.get(side).toString(), "--widen");
            run(tools, "lazuli.loader.core.mapping.RemapTool", "--tiny", dep("calamus").toString(), "--from", ns,
                    "--to", "intermediary", "--in", game.toString(), "--out", inter.get(side).toString());
        }
        Path gen = out.resolve("gen");
        run(tools, "lazuli.loader.idl.HookGen", "loader/hooks/b1.7.3.hooks", dep("calamus").toString(),
                dep("feather").toString(), dep("game-server").toString(), dep("game-client").toString(),
                gen.resolve("java").toString(), gen.resolve("lazuli-hooks-b1.7.3.tsv").toString());
        Path hooks = compile("hooks", cp(asm, spi, launch, core), gen.resolve("java").toString());
        List<Path> fabric = Arrays.asList(dep("fabric-loader"), dep("mixin"));
        Path host = compile("host", cp(asm, fabric, spi, launch, core), "loader/host-ornithe/src");
        Path hostTools = compile("host-tools", cp(asm, spi, launch, core), "loader/host-ornithe/tools");
        Path jarmod = compile("jarmod", cp(asm, spi), "loader/adapters/jarmod/src");
        Path jarmodAgent = compile("jarmodagent", cp(asm, spi), "loader/adapters/jarmodagent/src");
        Path stationApi = compile("stationapi", cp(asm, spi), "loader/adapters/stationapi/src");
        Path wideIds = compile("wideids", cp(asm, spi, launch, core, hooks), "loader/adapters/wideids/src");
        Path mlCommon = compile("modloader-common", cp(asm, spi), "loader/adapters/modloader/common/src");
        Path mlClient = compile("modloader-client", cp(asm, spi, mlCommon), "loader/adapters/modloader/client/src");
        Path mlNamed = compile("modloader-server", cp(asm, spi, launch, core, mlCommon, named.get("server")),
                "loader/adapters/modloader/server/src");
        Path mlJar = out.resolve("classes/modloader-server-named.jar");
        jar(mlJar, tree(mlNamed));
        Path ml = out.resolve("classes/modloader-server-intermediary.jar");
        run(tools, "lazuli.loader.core.mapping.RemapTool", "--tiny", dep("calamus").toString(),
                dep("feather").toString(), "--from", "named", "--to", "intermediary", "--in", mlJar.toString(),
                "--out", ml.toString(), "--cp", named.get("server").toString());
        // the host adapter and the per-mod patches that run at its guests' ticks (lazuli.loader.modpatch.<mod>.*Patch)
        Path hostSpi = compile("host-adapter", cp(asm, spi, core, hooks), "loader/adapters/host/src:loader/mod-patches");
        Map<String, byte[]> hostGame = gameHalf("host-game", "loader/adapters/host/game", tools, cp(asm, spi, launch,
                core, hooks, wideIds, hostSpi, named.get("client")), named.get("client"));
        Path worldKit = compile("worldkit", cp(asm, spi), "loader/tools/worldkit/src");
        Map<String, byte[]> worldKitGame = gameHalf("worldkit-game", "loader/tools/worldkit/game", tools, cp(asm, spi,
                launch, core, hooks, worldKit, named.get("client")), named.get("client"));
        // the 1.2.5 bridge: its adapter and its game-linked ModLoader API (classes/bridge125-game-NS.jar)
        Path bridge = compile("bridge125", cp(asm, spi, mlCommon), "loader/adapters/bridge125/src");
        Map<String, byte[]> bridgeGame = gameHalf("bridge125-game", "loader/adapters/bridge125/game", tools, cp(asm,
                spi, core, hooks, named.get("client"), dep("lwjgl")), named.get("client"));
        List<Path> testPath = cp(asm, spi, launch, core, idl, hooks, jarmod, jarmodAgent, wideIds, mlCommon, mlClient,
                hostSpi, worldKit, stationLaunch, stationApi, bridge);
        testPath.add(compile("tests", testPath, "loader/tests/src"));
        run(testPath, "lazuli.loader.tests.RunTests", inter.get("server").toString(), inter.get("client").toString(),
                gen.resolve("lazuli-hooks-b1.7.3.tsv").toString(), dep("game-client").toString(), dep("calamus")
                        .toString(), dep("game-server").toString(), dep("calamus-125").toString(), out.toString());
        for (String side : Arrays.asList("server", "client")) {
            Path mixins = out.resolve("classes/mixin-" + side + "/lazuli/loader/host/ornithe");
            deleteTree(mixins);
            for (String ns : Arrays.asList("intermediary", "official")) {
                String game = (ns.equals("official") ? dep("game-" + side) : inter.get(side)).toString();
                List<String> targets = new ArrayList<>(Arrays.asList(game, mixins.toString(),
                        ns.equals("official") ? "Official" : ""));
                if (side.equals("server")) {
                    targets.add(ml.toString());
                }
                run(cp(asm, spi, launch, core, hostTools), "lazuli.loader.host.ornithe.tools.MixinTargets",
                        targets.toArray(new String[0]));
            }
            Map<String, byte[]> entries = new TreeMap<>();
            for (Path dir : Arrays.asList(spi, launch, core, hooks, host, jarmod, jarmodAgent, wideIds, stationApi, mlCommon,
                    bridge, out.resolve("classes/mixin-" + side))) {
                entries.putAll(tree(dir));
            }
            entries.putAll(tree(root.resolve("loader/host-ornithe/resources")));
            // MixinExtras newer than Fabric Loader's own: Fabric runs the newest copy (loader/docs/RESOLVER.md)
            entries.put("META-INF/jars/" + deps.get("mixinextras")[0], Files.readAllBytes(dep("mixinextras")));
            String services = "lazuli.loader.adapter.jarmod.JarModAdapter\n"
                    + "lazuli.loader.adapter.jarmodagent.JarModAgentAdapter\n"
                    + "lazuli.loader.adapter.wideids.WideIdsAdapter\nlazuli.loader.adapter.bridge125.Bridge125Adapter\n"
                    + "lazuli.loader.adapter.stationapi.StationApiAdapter\n";
            if (side.equals("server")) {
                entries.putAll(unjar(ml));
                services += "lazuli.loader.adapter.modloader.server.ServerAdapter\n";
            } else {
                entries.putAll(tree(mlClient));
                entries.putAll(bridgeGame);
                entries.put("lazuli/bridge125/calamus-1.2.5.tiny", unjar(dep("calamus-125")).get("mappings/mappings.tiny"));
                entries.putAll(tree(hostSpi));
                entries.putAll(hostGame);
                entries.putAll(tree(worldKit));
                entries.putAll(worldKitGame);
                services += "lazuli.loader.adapter.modloader.client.ClientAdapter\n"
                        + "lazuli.loader.adapter.host.HostAdapter\n"
                        + "lazuli.loader.tool.worldkit.WorldKitAdapter\n" + tree(hostSpi).keySet().stream().filter(k -> k
                        .matches("lazuli/loader/modpatch/\\w+/\\w+Patch\\.class")).map(k -> k.replace(".class", "\n")
                        .replace('/', '.')).collect(Collectors.joining());
            }
            entries.remove("fabric.mod.json.template");
            entries.put("fabric.mod.json", new String(Files.readAllBytes(root.resolve(
                    "loader/host-ornithe/resources/fabric.mod.json.template")), StandardCharsets.UTF_8)
                    .replace("@VERSION@", VERSION).replace("@ENVIRONMENT@", side).getBytes(StandardCharsets.UTF_8));
            entries.put("META-INF/services/lazuli.loader.spi.Adapter", services.getBytes(StandardCharsets.UTF_8));
            Path dist = out.resolve("dist/lazuli-loader-b1.7.3-" + side + "-" + VERSION + ".jar");
            jar(dist, entries);
            System.out.println(dist + " " + sha256(dist));
        }
        Path launchJar = out.resolve("dist/lazuli-loader-launch-" + VERSION + ".jar");
        Map<String, byte[]> launchEntries = tree(launch);
        launchEntries.putAll(tree(stationLaunch));
        launchEntries.put("META-INF/services/lazuli.loader.launch.PreDiscovery",
                "lazuli.loader.adapter.stationapi.bridge.BridgeStep\n".getBytes(StandardCharsets.UTF_8));
        launchEntries.put("META-INF/MANIFEST.MF", ("Manifest-Version: 1.0\nMain-Class: lazuli.loader.launch.Launch\n")
                .getBytes(StandardCharsets.UTF_8));
        jar(launchJar, launchEntries);
        System.out.println(launchJar + " " + sha256(launchJar));
        // the dedicated host's null-GL LWJGL (stand-ins completed from the real LWJGL), then the installer
        run(cp(asm, compile("nullgl", cp(asm), "loader/tools/nullgl/src")), "lazuli.loader.tool.nullgl.NullGl",
                dep("lwjgl").toString(), compile("nullgl-stubs", cp(dep("lwjgl")), "loader/tools/nullgl/stubs").toString(),
                out.resolve("dist/lazuli-loader-nullgl-" + VERSION + ".jar").toString(), "loader/installer/NOTICES");
        run(cp(compile("installer", cp(), "loader/installer/src")), "lazuli.loader.installer.InstallerBuilder");
    }

    /**
     * A module's game-linked classes ({@code host-game}: {@code lazuli/host/game-NS.jar}): compiled
     * against the named client, then remapped once per runtime namespace into nested archives the
     * module's adapter picks from at run time.
     */
    private Map<String, byte[]> gameHalf(String module, String sources, List<Path> tools, List<Path> classPath,
            Path client) throws Exception {
        Path named = out.resolve("classes/" + module + "-named.jar");
        jar(named, tree(compile(module, classPath, sources)));
        Map<String, byte[]> nested = new TreeMap<>();
        for (String ns : Arrays.asList("intermediary", "clientOfficial")) {
            Path mapped = out.resolve("classes/" + module + "-" + ns + ".jar");
            run(tools, "lazuli.loader.core.mapping.RemapTool", "--tiny", dep("calamus").toString(),
                    dep("feather").toString(), "--from", "named", "--to", ns, "--in", named.toString(), "--out",
                    mapped.toString(), "--cp", client.toString());
            nested.put("lazuli/" + module.substring(0, module.indexOf("-game")) + "/game-" + ns + ".jar",
                    Files.readAllBytes(mapped));
        }
        return nested;
    }

    private Path compile(String module, List<Path> classPath, String sources) throws IOException {
        Path dest = out.resolve("classes/" + module);
        deleteTree(dest);
        Files.createDirectories(dest);
        List<String> files = new ArrayList<>();
        for (String dir : sources.split(":")) {
            try (Stream<Path> walk = Files.walk(root.resolve(dir))) {
                walk.filter(p -> p.toString().endsWith(".java")).map(Path::toString).sorted().forEach(files::add);
            }
        }
        List<String> args = new ArrayList<>(JAVAC);
        args.addAll(Arrays.asList("-d", dest.toString(), "-cp",
                classPath.stream().map(Path::toString).collect(Collectors.joining(java.io.File.pathSeparator))));
        args.addAll(files);
        JavaCompiler javac = ToolProvider.getSystemJavaCompiler();
        if (javac.run(null, null, null, args.toArray(new String[0])) != 0) {
            throw new IllegalStateException("javac failed for " + module);
        }
        return dest;
    }

    private static void run(List<Path> classPath, String main, String... args) throws Exception {
        URL[] urls = new URL[classPath.size()];
        for (int i = 0; i < urls.length; i++) {
            urls[i] = classPath.get(i).toUri().toURL();
        }
        try (URLClassLoader loader = new URLClassLoader(urls, ClassLoader.getPlatformClassLoader())) {
            Method method = loader.loadClass(main).getMethod("main", String[].class);
            method.invoke(null, (Object) args);
        }
    }

    private static List<Path> cp(Object... parts) {
        List<Path> out = new ArrayList<>();
        for (Object part : parts) {
            for (Object p : part instanceof Path ? Arrays.asList(part) : (List<?>) part) {
                out.add((Path) p);
            }
        }
        return out;
    }

    private static Map<String, byte[]> tree(Path dir) throws IOException {
        Map<String, byte[]> entries = new TreeMap<>();
        try (Stream<Path> walk = Files.walk(dir)) {
            for (Path file : walk.filter(Files::isRegularFile).collect(Collectors.toList())) {
                entries.put(dir.relativize(file).toString().replace('\\', '/'), Files.readAllBytes(file));
            }
        }
        return entries;
    }

    private static Map<String, byte[]> unjar(Path jar) throws IOException {
        try (java.nio.file.FileSystem zip = java.nio.file.FileSystems.newFileSystem(jar, (ClassLoader) null)) {
            return tree(zip.getPath("/"));
        }
    }

    /** A reproducible archive: sorted entries, fixed timestamps. */
    private static void jar(Path file, Map<String, byte[]> entries) throws IOException {
        Files.createDirectories(file.getParent());
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(file))) {
            for (Map.Entry<String, byte[]> entry : new TreeMap<>(entries).entrySet()) {
                ZipEntry zipEntry = new ZipEntry(entry.getKey());
                zipEntry.setTime(new java.util.GregorianCalendar(2020, 0, 1).getTimeInMillis());
                zip.putNextEntry(zipEntry);
                zip.write(entry.getValue());
                zip.closeEntry();
            }
        }
    }

    private static void deleteTree(Path dir) throws IOException {
        if (Files.exists(dir)) {
            try (Stream<Path> walk = Files.walk(dir)) {
                for (Path p : walk.sorted(java.util.Comparator.reverseOrder()).collect(Collectors.toList())) {
                    Files.delete(p);
                }
            }
        }
    }

    private static String sha256(Path file) throws Exception {
        return java.util.HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(file)));
    }

    private static String env(String name, String fallback) {
        String value = System.getenv(name);
        return value == null || value.isEmpty() ? fallback : value;
    }
}
