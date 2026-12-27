package lazuli.loader.launch;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Enumeration;
import java.util.Properties;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * The namespace the game runs under, chosen before the host starts. Classic packs (jar-mods, and
 * ModLoader mods on the client) run with the side's official names, the names their code was
 * written against, so string lookups and classes built at run time link as they did on the
 * original launch. Everything else runs with the host's intermediary: StationAPI mixes, and any pack
 * with a Fabric mod (other than an adapter archive or one a pre-discovery step withheld), since Fabric
 * Loader remaps a mod's intermediary names to the runtime's only in development.
 *
 * <p>The setting {@code runtime-names} ({@code auto}, {@code official}, {@code intermediary}) is
 * read from the system property {@code lazuli.loader.runtime-names}, else from
 * {@code config/lazuli-loader.properties}; {@code auto} decides from the mod set.
 */
public final class NameMode {
    public static final String KEY = "runtime-names";
    public static final String OFFICIAL = "official";
    public static final String INTERMEDIARY = "intermediary";

    /** The decision and why it was taken. */
    public static final class Choice {
        public final String mode;
        public final boolean explicit;
        public final String reason;

        Choice(String mode, boolean explicit, String reason) {
            this.mode = mode;
            this.explicit = explicit;
            this.reason = reason;
        }

        /** The host namespace of this mode for a side: {@code clientOfficial}, or {@code intermediary}. */
        public String namespace(boolean server) {
            return mode.equals(OFFICIAL) ? (server ? "serverOfficial" : "clientOfficial") : INTERMEDIARY;
        }
    }

    private NameMode() {
    }

    public static Choice choose(Path gameDir, boolean server) throws IOException {
        String setting = setting(gameDir);
        if (setting.equals(OFFICIAL) || setting.equals(INTERMEDIARY)) {
            return new Choice(setting, true, KEY + "=" + setting);
        }
        if (!setting.equals("auto")) {
            throw new IllegalArgumentException(KEY + " must be auto, official or intermediary, not " + setting);
        }
        int jarMods = jarMods(gameDir);
        Scan mods = scanMods(gameDir.resolve("mods"));
        if (mods.stationApi) {
            return new Choice(INTERMEDIARY, false, "a StationAPI mod is present");
        }
        if (mods.fabric > 0) {
            // Fabric Loader remaps mods only in development: a Fabric mod's intermediary names link under no other
            return new Choice(INTERMEDIARY, false, mods.fabric + " Fabric mods");
        }
        if (jarMods > 0) {
            return new Choice(OFFICIAL, false, jarMods + " jar-mods");
        }
        if (!server && mods.modLoader > 0) {
            return new Choice(OFFICIAL, false, mods.modLoader + " ModLoader mods");
        }
        return new Choice(INTERMEDIARY, false, "no classic archives");
    }

    /** The {@code runtime-names} setting, {@code auto} when unset. */
    static String setting(Path gameDir) throws IOException {
        String explicit = System.getProperty("lazuli.loader." + KEY);
        if (explicit != null) {
            return explicit.trim();
        }
        Path file = gameDir.resolve("config").resolve("lazuli-loader.properties");
        Properties settings = new Properties();
        if (Files.isRegularFile(file)) {
            try (InputStream in = Files.newInputStream(file)) {
                settings.load(in);
            }
        }
        return settings.getProperty(KEY, "auto").trim();
    }

    /** The archives {@code jarmods.list} names that exist. */
    static int jarMods(Path gameDir) throws IOException {
        Path list = gameDir.resolve("jarmods.list");
        if (!Files.isRegularFile(list)) {
            return 0;
        }
        int count = 0;
        for (String line : Files.readAllLines(list, StandardCharsets.UTF_8)) {
            String entry = line.trim();
            if (!entry.isEmpty() && !entry.startsWith("#") && Files.isRegularFile(gameDir.resolve(entry))) {
                count++;
            }
        }
        return count;
    }

    private static final class Scan {
        int modLoader;
        int fabric;
        boolean stationApi;
    }

    private static Scan scanMods(Path dir) throws IOException {
        Scan scan = new Scan();
        if (!Files.isDirectory(dir)) {
            return scan;
        }
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir)) {
            for (Path path : stream) {
                String name = path.getFileName().toString();
                if (Files.isRegularFile(path) && (name.endsWith(".jar") || name.endsWith(".zip"))) {
                    scanArchive(path, scan);
                }
            }
        }
        return scan;
    }

    private static void scanArchive(Path path, Scan scan) throws IOException {
        try (ZipFile zip = new ZipFile(path.toFile())) {
            ZipEntry fabric = zip.getEntry("fabric.mod.json");
            if (fabric != null) {
                try (InputStream in = zip.getInputStream(fabric)) {
                    scan.stationApi |= new String(readAll(in), StandardCharsets.UTF_8).contains("\"stationapi\"");
                }
                if (zip.getEntry("META-INF/services/lazuli.loader.spi.Adapter") == null && !withheld(path)) {
                    scan.fabric++;
                }
                return;
            }
            for (Enumeration<? extends ZipEntry> e = zip.entries(); e.hasMoreElements();) {
                String entry = e.nextElement().getName();
                if (entry.startsWith("mod_") && entry.endsWith(".class") && entry.indexOf('/') < 0) {
                    scan.modLoader++;
                    return;
                }
            }
        } catch (java.util.zip.ZipException unreadable) {
            // not an archive the host or an adapter could load either
        }
    }

    /** Whether a pre-discovery step withheld the archive from Fabric for an adapter to start ({@link PreDiscovery}). */
    private static boolean withheld(Path path) {
        String self = path.toAbsolutePath().normalize().toString();
        for (String entry : System.getProperty(PreDiscovery.WITHHELD, "").split(java.io.File.pathSeparator)) {
            if (entry.substring(entry.indexOf('=') + 1).equals(self)) {
                return true;
            }
        }
        return false;
    }

    private static byte[] readAll(InputStream in) throws IOException {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        for (int n = in.read(buffer); n >= 0; n = in.read(buffer)) {
            out.write(buffer, 0, n);
        }
        return out.toByteArray();
    }
}
