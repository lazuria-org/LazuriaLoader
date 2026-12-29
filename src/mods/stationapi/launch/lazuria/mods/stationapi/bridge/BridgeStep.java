package lazuria.mods.stationapi.bridge;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;
import lazuria.launch.PreDiscovery;

/**
 * The launcher's StationAPI step. StationAPI and its mods are Fabric mods built against the Babric
 * intermediary, and Fabric loads mods only in the host's runtime namespace, Calamus gen2 on Ornithe.
 * When {@code mods/} holds an archive that names Babric classes, this step writes the folder Fabric
 * reads ({@link ModsBridge}, under {@code .lazuria/stationapi/mods}) and points Fabric at it with
 * {@code fabric.modsFolder}. A blocked Fabric copy also needs a filtered folder. It fails closed when the Babric
 * mappings or the libraries the Babric platform puts on the class path are missing.
 */
public final class BridgeStep implements PreDiscovery {
    public static final String MAPPINGS = "lazuria.stationapi.mappings";
    public static final String REPORT = "lazuria.stationapi.report";
    /** The libraries of Babric's instance (babric/prism-instance), each by one class it holds. */
    static final String[][] LIBRARIES = {
        {"org/apache/logging/log4j/LogManager.class", "org.apache.logging.log4j:log4j-api:2.16.0"},
        {"org/apache/logging/log4j/core/LoggerContext.class", "org.apache.logging.log4j:log4j-core:2.16.0"},
        {"org/slf4j/LoggerFactory.class", "org.slf4j:slf4j-api:1.8.0-beta4"},
        {"com/google/gson/Gson.class", "com.google.code.gson:gson:2.8.9"},
        {"com/google/common/collect/ImmutableList.class", "com.google.guava:guava:31.0.1-jre"},
        {"com/google/common/util/concurrent/internal/InternalFutureFailureAccess.class",
            "com.google.guava:failureaccess:1.0.1"},
        {"org/apache/commons/lang3/StringUtils.class", "org.apache.commons:commons-lang3:3.12.0"},
        {"org/apache/commons/io/IOUtils.class", "commons-io:commons-io:2.11.0"},
        {"org/apache/commons/codec/binary/Hex.class", "commons-codec:commons-codec:1.15"},
    };

    /** The host's mappings, read only when an archive needs remapping. */
    public interface Source {
        TinyFile read() throws IOException;
    }

    @Override
    public void prepare(Plan plan) throws IOException {
        run(plan.gameDir(), plan.mods(), ClassLoader.getSystemClassLoader(), BridgeStep::calamus);
    }

    /**
     * Bridges the Fabric archives of {@code mods} when one names Babric classes, and points Fabric at
     * the bridged folder; returns what it did, empty when nothing needs remapping or filtering.
     */
    public static List<ModsBridge.Entry> run(Path gameDir, List<Path> mods, ClassLoader libraries, Source calamus)
            throws IOException {
        List<Path> fabric = new ArrayList<>();
        Set<Path> babric = new LinkedHashSet<>();
        for (Path archive : mods) {
            if (fabricMod(archive)) {
                fabric.add(archive);
                if (namesBabric(Files.readAllBytes(archive))) {
                    babric.add(archive);
                }
            }
        }
        if (babric.isEmpty() && !blockedFabric(gameDir)) {
            return new ArrayList<>();
        }
        if (System.getProperty("fabric.modsFolder") != null) {
            throw new BridgeException("fabric.modsFolder is set, but the StationAPI bridge chooses Fabric's mods folder");
        }
        if (!babric.isEmpty()) {
            checkLibraries(libraries);
        }
        if (!babric.isEmpty() && jarMods(gameDir) && !netOpen()) {
            throw new BridgeException("StationAPI needs Java 17, where ModLoader's jar-mod cannot reach"
                    + " URLClassLoader.addURL: start the game with --add-opens java.base/java.net=ALL-UNNAMED");
        }
        Path babricJar = babric.isEmpty() ? null : babricMappings(gameDir);
        Path output = gameDir.resolve(".lazuria").resolve("stationapi").resolve("mods");
        List<ModsBridge.Entry> entries = ModsBridge.prepare(fabric, babric, output,
                babricJar == null ? "as-is" : ModsBridge.sha256(Files.readAllBytes(babricJar)),
                () -> join(babricJar, calamus));
        for (ModsBridge.Entry entry : entries) {
            System.out.println("[lazuria-loader] stationapi-bridge: " + entry.file + " " + entry.action);
        }
        System.setProperty("fabric.modsFolder", output.toString());
        System.setProperty(REPORT, output.resolve(ModsBridge.REPORT).toString());
        return entries;
    }

    /** Fabric looks in mods/ itself. Disabling a rejected copy by id would disable the kept copy too. */
    private static boolean blockedFabric(Path gameDir) throws IOException {
        Path folder = gameDir.resolve("mods");
        if (Files.isDirectory(folder)) {
            try (DirectoryStream<Path> files = Files.newDirectoryStream(folder, "*.{jar,zip}")) {
                for (Path file : files) {
                    if (lazuria.launch.ResolveMods.isBlocked(file) && fabricMod(file)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static BridgeMappings join(Path babricJar, Source calamus) {
        try {
            return BridgeMappings.join(TinyFile.fromJar(babricJar), calamus.read());
        } catch (IOException error) {
            throw new BridgeException("cannot read the mappings: " + error);
        }
    }

    /** The host's own mappings, {@code mappings/mappings.tiny} on the class path; Calamus gen2 on Ornithe. */
    static TinyFile calamus() throws IOException {
        URL url = BridgeStep.class.getClassLoader().getResource("mappings/mappings.tiny");
        if (url == null) {
            throw new BridgeException("no mappings/mappings.tiny on the class path: the host's Calamus mappings");
        }
        try (InputStream in = url.openStream()) {
            String text = new String(TinyFile.readAll(in), StandardCharsets.UTF_8);
            if (!NameRemapper.mentionsCalamus(text)) {
                throw new BridgeException(url + " are not Calamus gen2 mappings; the bridge runs on the Ornithe host");
            }
            return TinyFile.parse(text);
        }
    }

    /** The {@value #MAPPINGS} setting, else the one {@code intermediary-upstream-*.jar} in the game directory. */
    static Path babricMappings(Path gameDir) throws IOException {
        String setting = System.getProperty(MAPPINGS);
        if (setting != null) {
            Path explicit = gameDir.resolve(setting).normalize();
            if (!Files.isRegularFile(explicit)) {
                throw new BridgeException(MAPPINGS + " names " + explicit + ", which does not exist");
            }
            return explicit;
        }
        List<Path> found = new ArrayList<>();
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(gameDir, "intermediary-upstream-*.jar")) {
            for (Path p : stream) {
                found.add(p);
            }
        }
        if (found.size() != 1) {
            throw new BridgeException("StationAPI archives need Babric's mappings: put the one"
                    + " intermediary-upstream-b1.7.3-v2.jar (maven.glass-launcher.net/babric) in " + gameDir
                    + " or set " + MAPPINGS + "; found " + found.size());
        }
        return found.get(0);
    }

    /** Fails naming each Babric platform library the class path lacks. */
    static void checkLibraries(ClassLoader loader) {
        List<String> missing = new ArrayList<>();
        for (String[] library : LIBRARIES) {
            if (loader.getResource(library[0]) == null) {
                missing.add(library[1]);
            }
        }
        if (!missing.isEmpty()) {
            throw new BridgeException("StationAPI runs on the Babric platform's libraries; add to the class path: "
                    + String.join(", ", missing));
        }
    }

    /** Whether the game has a jar-mod. */
    static boolean jarMods(Path gameDir) throws IOException {
        return !lazuria.launch.JarMods.of(gameDir).isEmpty();
    }

    /** Whether {@code java.net} is open to class-path code: always on Java 8, by {@code --add-opens} later. */
    static boolean netOpen() {
        try {
            Class<?> module = Class.forName("java.lang.Module");
            Object base = Class.class.getMethod("getModule").invoke(java.net.URLClassLoader.class);
            Object unnamed = ClassLoader.class.getMethod("getUnnamedModule").invoke(ClassLoader.getSystemClassLoader());
            return (Boolean) module.getMethod("isOpen", String.class, module).invoke(base, "java.net", unnamed);
        } catch (ClassNotFoundException java8) {
            return true;
        } catch (ReflectiveOperationException error) {
            throw new BridgeException("cannot tell whether java.net is open: " + error);
        }
    }

    static boolean fabricMod(Path archive) throws IOException {
        try (ZipFile zip = new ZipFile(archive.toFile())) {
            return zip.getEntry("fabric.mod.json") != null;
        } catch (java.util.zip.ZipException unreadable) {
            return false; // not an archive Fabric could load either
        }
    }

    /** Whether a class, JSON or access widener entry, or one of a nested archive, names a Babric class. */
    static boolean namesBabric(byte[] archive) throws IOException {
        try (ZipInputStream zip = new ZipInputStream(new java.io.ByteArrayInputStream(archive))) {
            for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                String name = entry.getName();
                boolean nested = name.startsWith("META-INF/jars/") && name.endsWith(".jar");
                if (!nested && !name.endsWith(".class") && !ArchiveRemapper.metadata(name)) {
                    continue;
                }
                byte[] bytes = TinyFile.readAll(zip);
                if (nested ? namesBabric(bytes) : babricText(bytes)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean babricText(byte[] bytes) {
        String text = new String(bytes, StandardCharsets.ISO_8859_1);
        return text.contains("net/minecraft/class_") || text.contains("net.minecraft.class_");
    }
}
