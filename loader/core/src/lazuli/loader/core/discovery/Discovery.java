package lazuli.loader.core.discovery;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import lazuli.loader.spi.Archive;
import lazuli.loader.spi.Environment;
import lazuli.loader.spi.LoaderException;

/**
 * Lists the archives of a game directory: {@code jarmods.list} in install order, then
 * {@code mods/} sorted by file name, without those the resolver's plan does not load (the same mod in another
 * ecosystem). Archives with a {@code fabric.mod.json} belong to the host, unless a pre-discovery step withheld
 * them from it.
 */
public final class Discovery {
    public static final String JARMODS_LIST = "jarmods.list";

    private Discovery() {
    }

    public static List<ArchiveFile> discover(Environment environment) throws IOException {
        List<ArchiveFile> out = new ArrayList<>();
        Path list = environment.gameDir().resolve(JARMODS_LIST);
        if (Files.isRegularFile(list)) {
            int order = 0;
            for (String line : Files.readAllLines(list, StandardCharsets.UTF_8)) {
                String entry = line.trim();
                if (entry.isEmpty() || entry.startsWith("#")) {
                    continue;
                }
                Path archive = environment.gameDir().resolve(entry).normalize();
                if (!Files.isRegularFile(archive)) {
                    throw new LoaderException("discover.jarmod-missing", entry + " listed in " + JARMODS_LIST);
                }
                if (lazuli.loader.launch.ResolveMods.isBlocked(archive)) {
                    continue; // the same mod in another ecosystem runs instead (loader/docs/RESOLVER.md)
                }
                out.add(ArchiveFile.open(archive, Archive.Origin.JARMODS, order++));
            }
        }
        List<Path> mods = new ArrayList<>();
        Path dir = environment.modsDir();
        if (Files.isDirectory(dir)) {
            try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir)) {
                for (Path path : stream) {
                    String name = path.getFileName().toString();
                    if (Files.isRegularFile(path) && (name.endsWith(".jar") || name.endsWith(".zip"))
                            && !lazuli.loader.launch.ResolveMods.isBlocked(path)) {
                        mods.add(path);
                    }
                }
            }
        }
        Collections.sort(mods, (a, b) -> a.getFileName().toString().compareTo(b.getFileName().toString()));
        for (int i = 0; i < mods.size(); i++) {
            // an archive Fabric runs is listed, not read whole: the core reads a few of its entries
            boolean host = fabric(mods.get(i)) && !withheld(mods.get(i));
            out.add(host ? ArchiveFile.listed(mods.get(i), Archive.Origin.HOST, i)
                    : ArchiveFile.open(mods.get(i), Archive.Origin.MODS, i));
        }
        return out;
    }

    /** Whether the archive carries a {@code fabric.mod.json}; one {@code java.util.zip} refuses is read whole. */
    private static boolean fabric(Path path) throws IOException {
        try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(path.toFile())) {
            return zip.getEntry("fabric.mod.json") != null;
        } catch (java.util.zip.ZipException refused) {
            return ArchiveFile.open(path, Archive.Origin.MODS, 0).has("fabric.mod.json");
        }
    }

    /** An archive a pre-discovery step kept from Fabric: an adapter owns it, so it is offered to {@code classify}. */
    private static boolean withheld(Path path) {
        String abs = path.toAbsolutePath().normalize().toString();
        for (String entry : System.getProperty(lazuli.loader.launch.PreDiscovery.WITHHELD, "").split(java.io.File.pathSeparator)) {
            if (entry.endsWith("=" + abs)) {
                return true;
            }
        }
        return false;
    }
}
