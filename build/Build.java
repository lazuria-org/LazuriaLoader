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
 * Builds the Java lazuria-loader: {@code java build/Build.java fetch|check}. {@code fetch}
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
        for (String line : Files.readAllLines(root.resolve("build/deps.properties"), StandardCharsets.UTF_8)) {
            if (!line.startsWith("#") && line.contains("=")) {
                deps.put(line.substring(0, line.indexOf('=')), line.substring(line.indexOf('=') + 1).split(" "));
            }
        }
        depDir = Paths.get(env("LAZURIA_LOADER_DEPS", root.resolve("local/loader-deps").toString()));
        gameDir = Paths.get(env("LAZURIA_GAME_JARS", root.resolve("local/game").toString()));
    }

    public static void main(String[] args) throws Exception {
        Build build = new Build();
        switch (args.length == 0 ? "check" : args[0]) {
            case "fetch" -> build.fetch();
            case "check" -> build.check();
            default -> throw new IllegalArgumentException("usage: java build/Build.java fetch|check");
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
                    ? " (set LAZURIA_GAME_JARS to the official JARs)" : " (run: java build/Build.java fetch)"));
        }
        return file;
    }

    private void check() throws Exception {
        List<Path> asm = Arrays.asList(dep("asm"), dep("asm-tree"), dep("asm-commons"), dep("asm-analysis"));
        Path spi = compile("spi", new ArrayList<>(), "src/api/java");
        jar(out.resolve("dist/lazuria-plugin-api-" + VERSION + ".jar"), tree(compile("plugin-api", cp(),
                "src/multiplayer/java/lazuria/multiplayer/plugins/api")));
        Path launch = compile("launch", new ArrayList<>(), "src/launch/java");
        // the same-mod rule's curated names: per-mod knowledge, kept with the mod patches
        Files.copy(root.resolve("src/mods/patches/samemod/same-mod.txt"),
                launch.resolve("lazuria/launch/same-mod.txt"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        Path stationLaunch = compile("stationapi-launch", cp(launch), "src/mods/stationapi/launch");
        Path core = compile("core", cp(asm, spi, launch), "src/core/java");
        Path idl = compile("idl", cp(asm, spi, core), "src/hooks/java");
        List<Path> tools = cp(asm, spi, launch, core, idl);
        Map<String, Path> named = new TreeMap<>();
        Map<String, Path> inter = new TreeMap<>();
        for (String side : Arrays.asList("server", "client")) {
            String ns = side + "Official";
            Path game = dep("game-" + side);
            named.put(side, out.resolve("game/" + side + "-named.jar"));
            inter.put(side, out.resolve("game/" + side + "-intermediary.jar"));
            run(tools, "lazuria.core.mapping.RemapTool", "--tiny", dep("calamus").toString(),
                    dep("feather").toString(), "--from", ns, "--to", "named", "--in", game.toString(), "--out",
                    named.get(side).toString(), "--widen");
            run(tools, "lazuria.core.mapping.RemapTool", "--tiny", dep("calamus").toString(), "--from", ns,
                    "--to", "intermediary", "--in", game.toString(), "--out", inter.get(side).toString());
        }
        Path gen = out.resolve("gen");
        run(tools, "lazuria.hooks.gen.HookGen", "src/hooks/b1.7.3.hooks", dep("calamus").toString(),
                dep("feather").toString(), dep("game-server").toString(), dep("game-client").toString(),
                gen.resolve("java").toString(), gen.resolve("lazuria-hooks-b1.7.3.tsv").toString());
        Path hooks = compile("hooks", cp(asm, spi, launch, core), gen.resolve("java").toString());
        List<Path> fabric = Arrays.asList(dep("fabric-loader"), dep("mixin"));
        Path host = compile("host", cp(asm, fabric, spi, launch, core), "src/fabric/java");
        Path hostTools = compile("host-tools", cp(asm, spi, launch, core), "src/fabric/tools");
        Path jarmod = compile("jarmod", cp(asm, spi), "src/mods/jarmod/java");
        Path jarmodAgent = compile("jarmodagent", cp(asm, spi), "src/mods/jarmodagent/java");
        Path stationApi = compile("stationapi", cp(asm, spi), "src/mods/stationapi/java");
        Path wideIds = compile("wideids", cp(asm, spi, launch, core, hooks), "src/mods/wideids/java");
        Path mlCommon = compile("modloader-common", cp(asm, spi), "src/mods/modloader/common/java");
        Path mlClient = compile("modloader-client", cp(asm, spi, mlCommon), "src/mods/modloader/client/java");
        Path mlNamed = compile("modloader-server", cp(asm, spi, launch, core, mlCommon, named.get("server")),
                "src/mods/modloader/server/java");
        Path mlJar = out.resolve("classes/modloader-server-named.jar");
        jar(mlJar, tree(mlNamed));
        Path ml = out.resolve("classes/modloader-server-intermediary.jar");
        run(tools, "lazuria.core.mapping.RemapTool", "--tiny", dep("calamus").toString(),
                dep("feather").toString(), "--from", "named", "--to", "intermediary", "--in", mlJar.toString(),
                "--out", ml.toString(), "--cp", named.get("server").toString());
        // the host adapter and the per-mod patches that run at its guests' ticks (lazuria.mods.patches.<mod>.*Patch)
        Path hostSpi = compile("host-adapter", cp(asm, spi, launch, core, hooks), "src/multiplayer/java:src/mods/patches");
        // Native tests use the actual plugin runtime. Only the API is a compile dependency for plugins.
        Map<String, byte[]> kit = tree(hostSpi);
        kit.keySet().removeIf(k -> !k.matches("lazuria/multiplayer/plugins/[^/]+[.]class"));
        kit.put("META-INF/LICENSE", Files.readAllBytes(root.resolve("LICENSE")));
        jar(out.resolve("dist/lazuria-plugin-testkit-" + VERSION + ".jar"), kit);
        Map<String, byte[]> hostGame = gameHalf("host-game", "src/multiplayer/game", tools, cp(asm, spi, launch,
                core, hooks, wideIds, hostSpi, named.get("client")), named.get("client"));
        Path worldKit = compile("worldkit", cp(asm, spi), "src/tools/worldkit/java");
        Map<String, byte[]> worldKitGame = gameHalf("worldkit-game", "src/tools/worldkit/game", tools, cp(asm, spi,
                launch, core, hooks, worldKit, named.get("client")), named.get("client"));
        // the 1.2.5 bridge: its adapter and its game-linked ModLoader API (classes/bridge125-game-NS.jar)
        Path bridge = compile("bridge125", cp(asm, spi, mlCommon), "src/mods/bridge125/java");
        Map<String, byte[]> bridgeGame = gameHalf("bridge125-game", "src/mods/bridge125/game", tools, cp(asm,
                spi, core, hooks, wideIds, named.get("client"), dep("lwjgl")), named.get("client"));
        Path installer = compile("installer", cp(), "src/tools/installer/java");
        List<Path> testPath = cp(installer, asm, spi, launch, core, idl, hooks, jarmod, jarmodAgent, wideIds, mlCommon, mlClient,
                hostSpi, worldKit, stationLaunch, stationApi, bridge);
        testPath.add(compile("tests", testPath, "src/test/java"));
        run(testPath, "lazuria.tests.RunTests", inter.get("server").toString(), inter.get("client").toString(),
                gen.resolve("lazuria-hooks-b1.7.3.tsv").toString(), dep("game-client").toString(), dep("calamus")
                        .toString(), dep("game-server").toString(), dep("calamus-125").toString(), out.toString());
        for (String side : Arrays.asList("server", "client")) {
            Path mixins = out.resolve("classes/mixin-" + side + "/lazuria/fabric");
            deleteTree(mixins);
            for (String ns : Arrays.asList("intermediary", "official")) {
                String game = (ns.equals("official") ? dep("game-" + side) : inter.get(side)).toString();
                List<String> targets = new ArrayList<>(Arrays.asList(game, mixins.toString(),
                        ns.equals("official") ? "Official" : ""));
                if (side.equals("server")) {
                    targets.add(ml.toString());
                }
                run(cp(asm, spi, launch, core, hostTools), "lazuria.fabric.tools.MixinTargets",
                        targets.toArray(new String[0]));
            }
            Map<String, byte[]> entries = new TreeMap<>();
            for (Path dir : Arrays.asList(spi, launch, core, hooks, host, jarmod, jarmodAgent, wideIds, stationApi, mlCommon,
                    bridge, out.resolve("classes/mixin-" + side))) {
                entries.putAll(tree(dir));
            }
            entries.putAll(tree(root.resolve("src/fabric/resources")));
            // MixinExtras newer than Fabric Loader's own: Fabric runs the newest copy (docs/resolver/README.md)
            entries.put("META-INF/jars/" + deps.get("mixinextras")[0], Files.readAllBytes(dep("mixinextras")));
            String services = "lazuria.mods.jarmod.JarModAdapter\n"
                    + "lazuria.mods.jarmodagent.JarModAgentAdapter\n"
                    + "lazuria.mods.wideids.WideIdsAdapter\nlazuria.mods.bridge125.Bridge125Adapter\n"
                    + "lazuria.mods.stationapi.StationApiAdapter\n";
            if (side.equals("server")) {
                entries.putAll(unjar(ml));
                services += "lazuria.mods.modloader.server.ServerAdapter\n";
            } else {
                entries.putAll(tree(mlClient));
                entries.putAll(bridgeGame);
                entries.put("lazuria/bridge125/calamus-1.2.5.tiny", unjar(dep("calamus-125")).get("mappings/mappings.tiny"));
                entries.putAll(tree(hostSpi));
                entries.putAll(hostGame);
                entries.putAll(tree(worldKit));
                entries.putAll(worldKitGame);
                services += "lazuria.mods.modloader.client.ClientAdapter\n"
                        + "lazuria.multiplayer.HostAdapter\n"
                        + "lazuria.tools.worldkit.WorldKitAdapter\n" + tree(hostSpi).keySet().stream().filter(k -> k
                        .matches("lazuria/mods/patches/\\w+/\\w+Patch\\.class")).map(k -> k.replace(".class", "\n")
                        .replace('/', '.')).collect(Collectors.joining());
            }
            entries.remove("fabric.mod.json.template");
            entries.put("fabric.mod.json", new String(Files.readAllBytes(root.resolve(
                    "src/fabric/resources/fabric.mod.json.template")), StandardCharsets.UTF_8)
                    .replace("@VERSION@", VERSION).replace("@ENVIRONMENT@", side).getBytes(StandardCharsets.UTF_8));
            entries.put("META-INF/services/lazuria.api.Adapter", services.getBytes(StandardCharsets.UTF_8));
            Path dist = out.resolve("dist/lazuria-loader-b1.7.3-" + side + "-" + VERSION + ".jar");
            jar(dist, entries);
            System.out.println(dist + " " + sha256(dist));
        }
        Path launchJar = out.resolve("dist/lazuria-loader-launch-" + VERSION + ".jar");
        Map<String, byte[]> launchEntries = tree(launch);
        launchEntries.putAll(tree(stationLaunch));
        launchEntries.put("META-INF/services/lazuria.launch.PreDiscovery",
                "lazuria.mods.stationapi.bridge.BridgeStep\n".getBytes(StandardCharsets.UTF_8));
        launchEntries.put("META-INF/MANIFEST.MF", ("Manifest-Version: 1.0\nMain-Class: lazuria.launch.Launch\n")
                .getBytes(StandardCharsets.UTF_8));
        jar(launchJar, launchEntries);
        System.out.println(launchJar + " " + sha256(launchJar));
        // the dedicated host's null-GL LWJGL (stand-ins completed from the real LWJGL), then the installer
        run(cp(asm, compile("nullgl", cp(asm), "src/tools/nullgl/java")), "lazuria.tools.nullgl.NullGl",
                dep("lwjgl").toString(), compile("nullgl-stubs", cp(dep("lwjgl")), "src/tools/nullgl/stubs").toString(),
                out.resolve("dist/lazuria-loader-nullgl-" + VERSION + ".jar").toString(), "src/tools/installer/NOTICES");
        run(cp(installer), "lazuria.tools.installer.InstallerBuilder");
    }

    /**
     * A module's game-linked classes ({@code host-game}: {@code lazuria/host/game-NS.jar}): compiled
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
            run(tools, "lazuria.core.mapping.RemapTool", "--tiny", dep("calamus").toString(),
                    dep("feather").toString(), "--from", "named", "--to", ns, "--in", named.toString(), "--out",
                    mapped.toString(), "--cp", client.toString());
            nested.put("lazuria/" + module.substring(0, module.indexOf("-game")) + "/game-" + ns + ".jar",
                    Files.readAllBytes(mapped));
        }
        return nested;
    }

    private Path compile(String module, List<Path> classPath, String sources) throws IOException {
        Path dest = out.resolve("classes/" + module);
        deleteTree(dest);
        Files.createDirectories(dest);
        List<String> files = new ArrayList<>();
        for (String dir : sources.split(":(?![/\\\\])")) { // not a drive's colon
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
    /** Fails when a service file names a class the archive does not hold: the game would stop at its start. */
    private static void named(Path archive, Map<String, byte[]> entries) {
        entries.forEach((name, bytes) -> {
            for (String provider : name.startsWith("META-INF/services/") ? new String(bytes, StandardCharsets.UTF_8)
                    .trim().split("\\s+") : new String[0]) {
                if (!entries.containsKey(provider.replace('.', '/') + ".class")) {
                    throw new IllegalStateException(archive + ": " + name + " names " + provider + ", which is not in it");
                }
            }
        });
    }

    private static void jar(Path file, Map<String, byte[]> entries) throws IOException {
        named(file, entries);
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
