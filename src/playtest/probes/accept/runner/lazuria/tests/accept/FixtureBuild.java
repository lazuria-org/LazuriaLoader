package lazuria.tests.accept;

import java.io.IOException;
import java.io.OutputStream;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import javax.tools.ToolProvider;

/**
 * Builds the fixture mods and the guest driver from {@code src/playtest/probes/accept}: each is compiled in Feather
 * names against the named client (and the player's jar-mods remapped to named), then remapped to the names
 * it ships in: intermediary for the Fabric mod, the client's official names for the ModLoader mod, the Forge
 * jar-mod and the guest driver.
 */
final class FixtureBuild {
    final Path fabricMod;
    final Path modLoaderMod;
    final Path forgeJarMod;
    /** The guest driver in the client's official names, and in intermediary: the guest picks one at boot. */
    final Path guestDriver;
    final Path guestDriverIntermediary;
    final Path guestBoot;
    private final AcceptInputs in;
    private final Path out;
    private final Path sources;

    FixtureBuild(AcceptInputs in, Path out) throws Exception {
        this.in = in;
        this.out = out;
        sources = in.root.resolve("src/playtest/probes/accept");
        Path named = in.loader.resolve("game/client-named.jar");
        Map<String, Path> jarModsNamed = new TreeMap<>();
        for (Map.Entry<String, Path> jarMod : in.jarMods.entrySet()) {
            Path mapped = out.resolve("named/" + jarMod.getKey() + ".jar");
            remap("clientOfficial", "named", jarMod.getValue(), mapped, in.client);
            jarModsNamed.put(jarMod.getKey(), mapped);
        }
        Path ml = jarModsNamed.get("modloader");
        Path mlmp = jarModsNamed.get("mlmp");
        Path forge = jarModsNamed.get("forge");
        modLoaderMod = official("modloader", List.of(named, ml, mlmp), out.resolve("lzfix-modloader.zip"));
        forgeJarMod = official("forge", List.of(named, ml, forge), out.resolve("lzfix-forge.zip"));
        Path fabricNamed = jar(compile("fabric", List.of(named, in.dep("fabric-loader-0.19.3.jar"))),
                out.resolve("named/lzfix-fabric.jar"), Map.of("fabric.mod.json",
                        Files.readAllBytes(sources.resolve("fabric/fabric.mod.json"))));
        fabricMod = out.resolve("lzfix-fabric.jar");
        remap("named", "intermediary", fabricNamed, fabricMod, named);
        Path guest = compile("guest", List.of(named, in.dep("fabric-loader-0.19.3.jar"), in.loader.resolve(
                "classes/launch"), in.loader.resolve("classes/host-game-named.jar"), in.loader.resolve(
                "classes/host-adapter"), in.loader.resolve("classes/core"), in.loader.resolve("classes/spi")));
        Map<String, byte[]> all = tree(guest);
        Map<String, byte[]> boot = new TreeMap<>();
        for (String side : List.of("GuestBoot", "HostBoot")) {
            String entry = "lazuria/tests/accept/guest/" + side + ".class";
            boot.put(entry, all.remove(entry));
        }
        guestBoot = write(out.resolve("guest-boot.jar"), boot);
        Path driverNamed = write(out.resolve("named/guest-driver.jar"), all);
        guestDriver = out.resolve("guest-driver.jar");
        Path hosting = in.loader.resolve("classes/host-game-named.jar"); // a guest's player is the game's player class
        remap("named", "clientOfficial", driverNamed, guestDriver, named, hosting);
        guestDriverIntermediary = out.resolve("guest-driver-intermediary.jar");
        remap("named", "intermediary", driverNamed, guestDriverIntermediary, named, hosting);
    }

    /** A fixture in the default package, compiled in named and remapped to the client's official names. */
    private Path official(String fixture, List<Path> classPath, Path archive) throws Exception {
        Path namedJar = jar(compile(fixture, classPath), out.resolve("named/lzfix-" + fixture + ".jar"), Map.of());
        remap("named", "clientOfficial", namedJar, archive, classPath.toArray());
        return archive;
    }

    private Path compile(String fixture, List<Path> classPath) throws IOException {
        Path dest = out.resolve("classes/" + fixture);
        Files.createDirectories(dest);
        List<String> args = new ArrayList<>(List.of("--release", "8", "-nowarn", "-encoding", "UTF-8", "-proc:none",
                "-d", dest.toString(), "-cp", classPath.stream().map(Path::toString)
                        .collect(Collectors.joining(java.io.File.pathSeparator))));
        try (Stream<Path> walk = Files.walk(sources.resolve(fixture))) {
            walk.filter(p -> p.toString().endsWith(".java")).map(Path::toString).sorted().forEach(args::add);
        }
        if (ToolProvider.getSystemJavaCompiler().run(null, null, null, args.toArray(new String[0])) != 0) {
            throw new IllegalStateException("the " + fixture + " fixture does not compile");
        }
        return dest;
    }

    private void remap(String from, String to, Path input, Path output, Object... classPath) throws Exception {
        List<String> args = new ArrayList<>(List.of("--tiny", in.dep("calamus-intermediary-gen2-b1.7.3-v2.jar")
                .toString(), in.dep("feather-gen2-b1.7.3+build.1-v2.jar").toString(), "--from", from, "--to", to, "--in",
                input.toString(), "--out", output.toString(), "--cp"));
        for (Object entry : classPath) {
            args.add(entry.toString());
        }
        List<URL> urls = new ArrayList<>();
        for (String dir : List.of("classes/core", "classes/spi", "classes/launch")) {
            urls.add(in.loader.resolve(dir).toUri().toURL());
        }
        for (String jar : List.of("asm-9.10.1.jar", "asm-tree-9.10.1.jar", "asm-commons-9.10.1.jar",
                "asm-analysis-9.10.1.jar")) {
            urls.add(in.dep(jar).toUri().toURL());
        }
        try (URLClassLoader tools = new URLClassLoader(urls.toArray(new URL[0]), ClassLoader.getPlatformClassLoader())) {
            tools.loadClass("lazuria.core.mapping.RemapTool").getMethod("main", String[].class)
                    .invoke(null, (Object) args.toArray(new String[0]));
        }
    }

    private static Path jar(Path classes, Path archive, Map<String, byte[]> resources) throws IOException {
        Map<String, byte[]> entries = tree(classes);
        entries.putAll(resources);
        return write(archive, entries);
    }

    static Map<String, byte[]> tree(Path dir) throws IOException {
        Map<String, byte[]> entries = new TreeMap<>();
        try (Stream<Path> walk = Files.walk(dir)) {
            for (Path file : walk.filter(Files::isRegularFile).toList()) {
                entries.put(dir.relativize(file).toString().replace('\\', '/'), Files.readAllBytes(file));
            }
        }
        return entries;
    }

    static Path write(Path archive, Map<String, byte[]> entries) throws IOException {
        Files.createDirectories(archive.getParent());
        try (OutputStream file = Files.newOutputStream(archive); ZipOutputStream zip = new ZipOutputStream(file)) {
            for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
                ZipEntry zipEntry = new ZipEntry(entry.getKey());
                zipEntry.setTime(946684800000L);
                zip.putNextEntry(zipEntry);
                zip.write(entry.getValue());
                zip.closeEntry();
            }
        }
        return archive;
    }
}
