package lazuria.tools.installer;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * A combined-pack instance ({@code prism --pack DIR [--libs DIR] [--name NAME]}): the loader instance with a
 * game folder (DIR becomes {@code .minecraft}: mods/, jarmods/, config and the pack's own files), extra
 * libraries on the class path (each JAR of the libs folder, shipped in the instance's {@code libraries/}), and the
 * Java the combined pack runs on: Java 21 and the options below, kept in the instance so players pass none.
 */
final class PackInstance {
    /** The Java a combined pack needs when it says nothing: some StationAPI mods are built for Java 21. */
    static final int JAVA_MAJOR = 21;
    /** The oldest Java that runs the loader: a pack whose mods are as old as the game says it is enough for it. */
    static final int OLDEST = 8;
    /**
     * The JVM options of a combined pack on Java 17 and later: ModLoader opens {@code URLClassLoader.addURL}
     * ({@code java.net}) and jar-mods read private fields of {@code java.lang}; InfSprites reaches into
     * {@code java.lang.invoke} and mods into {@code java.util}; Agenta and a classic pack's LegacyFix use the JDK's
     * HTTP and HTTPS handlers, as Babric
     * launcher profiles export it. In English: Java translates its log lines, and its numbers' decimal point, into the
     * computer's language, and testers send one another logs and settings files.
     */
    static final String JVM_OPTIONS = "-XX:+IgnoreUnrecognizedVMOptions --add-opens=java.base/java.net=ALL-UNNAMED"
            + " --add-opens=java.base/java.lang=ALL-UNNAMED --add-opens=java.base/java.lang.invoke=ALL-UNNAMED"
            + " --add-opens=java.base/java.util=ALL-UNNAMED --add-exports=java.base/sun.net.www.protocol.http=ALL-UNNAMED"
            + " --add-exports=java.base/sun.net.www.protocol.https=ALL-UNNAMED"
            + " -Duser.language=en -Duser.country=US";

    /**
     * The LWJGL 2 the instance runs on: Legacy Fabric's build, as Babric's instance does. The launchers' own
     * LWJGL 2.9.4 nightly does not load on Java 17 and later on Linux (its natives need the JDK's old libjawt).
     */
    static final String LWJGL = "2.9.4+legacyfabric.17";
    private static final String LEGACY_FABRIC = "https://maven.legacyfabric.net/org/lwjgl/lwjgl/";
    private static final String MOJANG = "https://libraries.minecraft.net/net/java/";

    final Path gameDir;
    final List<Path> libraries;
    final String name;
    /** More options of the pack's own for Java, as its author gives them to players; empty for none. */
    final String javaArgs;
    /** The oldest Java its mods run on. */
    final int least;

    PackInstance(Path gameDir, Path libs, String name) throws IOException {
        this(gameDir, libs, name, "", JAVA_MAJOR);
    }

    PackInstance(Path gameDir, Path libs, String name, String javaArgs, int least) throws IOException {
        this.javaArgs = javaArgs;
        this.least = least;
        if (!Files.isDirectory(gameDir)) {
            throw new IOException("--pack must name the game folder to ship: " + gameDir);
        }
        if (libs != null && !Files.isDirectory(libs)) {
            throw new IOException("--libs must name a folder of extra JARs: " + libs);
        }
        this.gameDir = gameDir;
        this.name = name;
        List<Path> jars = new ArrayList<Path>();
        if (libs != null) {
            try (Stream<Path> list = Files.list(libs)) {
                jars = list.filter(p -> Files.isRegularFile(p) && p.getFileName().toString().endsWith(".jar")).sorted()
                        .collect(Collectors.toList());
            }
        }
        this.libraries = jars;
    }

    /** The Javas a launcher may pick for it. */
    String majors() {
        return least < JAVA_MAJOR ? least + ", " + JAVA_MAJOR : String.valueOf(least);
    }

    /** The game folder's files by their place in the instance zip, under {@code .minecraft/}. */
    Map<String, Path> files(Path output) throws IOException {
        if (output.toAbsolutePath().normalize().startsWith(gameDir)) {
            throw new IOException("Choose --out outside the --pack folder so the ZIP cannot include itself.");
        }
        Map<String, Path> out = new TreeMap<String, Path>();
        try (Stream<Path> walk = Files.walk(gameDir)) {
            for (Path file : walk.filter(Files::isRegularFile).collect(Collectors.toList())) {
                String name = gameDir.relativize(file).toString().replace('\\', '/');
                check(file, name);
                out.put(".minecraft/" + name, file);
            }
        }
        for (Path jar : libraries) {
            check(jar, jar.getFileName().toString());
            out.put("libraries/" + jar.getFileName(), jar);
        }
        return out;
    }

    /** The installer ships every file. Stop on a host folder rather than quietly sending a world or password. */
    private static void check(Path file, String name) throws IOException {
        String path = name.toLowerCase(java.util.Locale.ROOT);
        String first = path.split("/", 2)[0];
        if (Files.isSymbolicLink(file) || path.endsWith(".p12") || path.endsWith(".pfx") || path.endsWith(".key")
                || path.endsWith(".pem") || java.util.Arrays.asList("auth", "saves", "versions", "server.properties", "ops.txt",
                "white-list.txt", "banned-players.txt", "banned-ips.txt", "launcher_accounts.json", "launcher_profiles.json",
                "server.log", "level.dat", "minecraft.jar", "minecraft_server.jar").contains(first)
                || path.endsWith("/level.dat") || path.equals("lazuria.toml") && hasPassword(file)) {
            throw new IOException("Leave " + name + " out of the instance. Use --pack with a separate folder of client files.");
        }
    }

    private static boolean hasPassword(Path file) throws IOException {
        for (String line : Files.readAllLines(file, java.nio.charset.StandardCharsets.UTF_8)) {
            if (line.trim().matches("(?:rcon\\.)?password\\s*=.*")) {
                return true;
            }
        }
        return false;
    }

    /** The patch's entries for the extra libraries: local files of the instance's {@code libraries/}. */
    String libraryEntries() {
        StringBuilder out = new StringBuilder();
        for (Path jar : libraries) {
            String file = jar.getFileName().toString();
            String artifact = file.substring(0, file.length() - ".jar".length()).replaceAll("[^A-Za-z0-9._-]", "_");
            out.append("    {\"name\": \"org.lazuria.pack:").append(artifact).append(":local\", \"MMC-hint\": \"local\", ")
                    .append("\"MMC-filename\": \"").append(file.replace("\"", "")).append("\"},\n");
        }
        return out.toString();
    }

    /** The instance's {@code org.lwjgl} component: {@link #LWJGL}, each file pinned by SHA-1 and size. */
    static String lwjglPatch() {
        String natives = "\"natives\": {\"linux\": \"natives-linux\", \"osx\": \"natives-osx\", "
                + "\"windows\": \"natives-windows\"}, \"extract\": {\"exclude\": [\"META-INF/\"]}";
        return "{\n"
                + "  \"formatVersion\": 1,\n"
                + "  \"uid\": \"org.lwjgl\",\n"
                + "  \"name\": \"LWJGL 2\",\n"
                + "  \"version\": \"" + LWJGL + "\",\n"
                + "  \"type\": \"release\",\n"
                + "  \"volatile\": true,\n"
                + "  \"libraries\": [\n"
                + "    " + artifact("net.java.jinput:jinput:2.0.5", MOJANG + "jinput/jinput/2.0.5/jinput-2.0.5.jar",
                        "39c7796b469a600f72380316f6b1f11db6c2c7c4", 208338) + ",\n"
                + "    " + artifact("net.java.jutils:jutils:1.0.0", MOJANG + "jutils/jutils/1.0.0/jutils-1.0.0.jar",
                        "e12fe1fda814bd348c1579329c86943d2cd3c6a6", 7508) + ",\n"
                + "    {\"name\": \"net.java.jinput:jinput-platform:2.0.5\", \"downloads\": {\"classifiers\": {"
                + classifier("linux", MOJANG + "jinput/jinput-platform/2.0.5/jinput-platform-2.0.5",
                        "7ff832a6eb9ab6a767f1ade2b548092d0fa64795", 10362) + ", "
                + classifier("osx", MOJANG + "jinput/jinput-platform/2.0.5/jinput-platform-2.0.5",
                        "53f9c919f34d2ca9de8c51fc4e1e8282029a9232", 12186) + ", "
                + classifier("windows", MOJANG + "jinput/jinput-platform/2.0.5/jinput-platform-2.0.5",
                        "385ee093e01f587f30ee1c8a2ee7d408fd732e16", 155179) + "}}, " + natives + "},\n"
                + "    " + artifact("org.lwjgl.lwjgl:lwjgl:" + LWJGL, LEGACY_FABRIC + "lwjgl/" + LWJGL + "/lwjgl-" + LWJGL
                        + ".jar", "b0d3b134274c82aa401c90b42f0572063b1bf735", 1081524) + ",\n"
                + "    " + artifact("org.lwjgl.lwjgl:lwjgl_util:" + LWJGL, LEGACY_FABRIC + "lwjgl_util/" + LWJGL
                        + "/lwjgl_util-" + LWJGL + ".jar", "60b2bc63267f55fda5295d470e61d9fc672fa14c", 180575) + ",\n"
                + "    {\"name\": \"org.lwjgl.lwjgl:lwjgl-platform:" + LWJGL + "\", \"downloads\": {\"classifiers\": {"
                + classifier("linux", LEGACY_FABRIC + "lwjgl-platform/" + LWJGL + "/lwjgl-platform-" + LWJGL,
                        "6b4690115497fae88493aaf2e102993fe1a3dd1a", 4434288) + ", "
                + classifier("osx", LEGACY_FABRIC + "lwjgl-platform/" + LWJGL + "/lwjgl-platform-" + LWJGL,
                        "720009ad4fb3ebc510d2452e97dec3b0c6b4182f", 1599360) + ", "
                + classifier("windows", LEGACY_FABRIC + "lwjgl-platform/" + LWJGL + "/lwjgl-platform-" + LWJGL,
                        "ef651faca2fc0fdf97ef53ed56bbe0881655a96e", 2491132) + "}}, " + natives + "}\n"
                + "  ]\n"
                + "}\n";
    }

    private static String artifact(String name, String url, String sha1, int size) {
        return "{\"name\": \"" + name + "\", \"downloads\": {\"artifact\": " + file(url, sha1, size) + "}}";
    }

    /** A natives classifier entry: {@code base}-natives-{@code os}.jar. */
    private static String classifier(String os, String base, String sha1, int size) {
        return "\"natives-" + os + "\": " + file(base + "-natives-" + os + ".jar", sha1, size);
    }

    private static String file(String url, String sha1, int size) {
        return "{\"sha1\": \"" + sha1 + "\", \"size\": " + size + ", \"url\": \"" + url + "\"}";
    }

    /**
     * The instance settings: Java 21's options in the instance (MultiMC 0.7 reads no options from a patch), and the
     * heap. A guest with mods of all three ecosystems walking new chunks for twelve minutes kept 430 to 470 MB live after each full
     * collection, with no growth in the loader's classes; 1.5 GB leaves the collector three times that.
     */
    String instanceCfg() {
        return "[General]\n"
                + "ConfigVersion=1.2\n"
                + "InstanceType=OneSix\n"
                + "AutomaticJava=true\n"
                + "OverrideMemory=true\n"
                + "MinMemAlloc=512\n"
                + "MaxMemAlloc=1536\n"
                + "OverrideJavaArgs=true\n"
                + "JvmArgs=-Dfabric.fixPackageAccess=true -Dfabric.gameVersion=b1.7.3 " + JVM_OPTIONS
                + (javaArgs.isEmpty() ? "" : " " + javaArgs) + "\n"
                + "name=" + name + "\n"
                + "notes=Lazuria Loader with a combined mod pack. Needs Java " + majors().replace(", ", " or ") + " (Edit, Settings, Java); "
                + "supply your own official Minecraft b1.7.3 through the launcher.\n";
    }
}
