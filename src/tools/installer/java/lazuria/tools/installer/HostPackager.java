package lazuria.tools.installer;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;

/** Writes the jar a host is started with ({@link HostStarter}), with a pack in it or without. */
final class HostPackager {
    private static final String GAME = ".minecraft/";
    private static final String LIBRARIES = "libraries/";

    private HostPackager() {
    }

    /** With {@code serverFiles}, a folder laid over the pack on a host alone; null for none. */
    static Path write(DepsManifest deps, Path outputJar, PackInstance pack, Path serverFiles) throws IOException {
        Map<String, byte[]> entries = new TreeMap<String, byte[]>();
        for (String name : new String[] {"ArchiveWriter", "DepsManifest", "DepsManifest$Entry", "HostBanner", "HostJava",
            "HostAcme", "HostBackups", "HostTls", "HostSecret", "HostLibraries", "HostStarter", "HostStarter$1", "HostStarter$Profile", "PackInstance", "PrismPackager"}) {
            String file = "lazuria/tools/installer/" + name + ".class";
            try (java.io.InputStream in = HostPackager.class.getResourceAsStream("/" + file)) {
                entries.put(file, ArchiveWriter.readAll(in));
            }
        }
        entries.put("META-INF/NOTICES", deps.readNotices());
        entries.put("META-INF/LICENSE", deps.readLicense());
        entries.put("lazuria-installer/deps.properties", ArchiveWriter.utf8(deps.text));
        for (String name : new String[] {"launch", "nullgl", "b1.7.3-client"}) {
            String jar = "lazuria-loader-" + name + "-" + DepsManifest.LOADER_VERSION + ".jar";
            entries.put("lazuria-installer/jars/" + jar, deps.readPackagedLoaderJar(jar));
        }
        Map<String, Path> files = new TreeMap<String, Path>();
        if (pack != null) {
            StringBuilder list = new StringBuilder();
            StringBuilder extra = new StringBuilder();
            StringBuilder digests = new StringBuilder();
            Map<String, Path> all = new TreeMap<String, Path>(pack.files(outputJar));
            if (serverFiles != null) {
                for (Path file : (Iterable<Path>) Files.walk(serverFiles).filter(Files::isRegularFile)::iterator) {
                    String relative = serverFiles.relativize(file).toString().replace('\\', '/');
                    String lower = relative.toLowerCase(java.util.Locale.ROOT);
                    if (Files.isSymbolicLink(file) || lower.startsWith("auth/") || lower.endsWith(".p12")
                            || lower.endsWith(".pfx") || lower.endsWith(".key") || lower.endsWith(".pem")) {
                        throw new IOException("Keep server credentials outside packs: " + relative);
                    }
                    all.put(GAME + relative, file);
                }
            }
            for (Map.Entry<String, Path> file : all.entrySet()) {
                String name = file.getKey();
                boolean library = name.startsWith(LIBRARIES);
                String path = name.substring((library ? LIBRARIES : GAME).length());
                (library ? extra : list).append(path).append('\n');
                files.put((library ? HostStarter.EXTRA : HostStarter.PACK) + path, file.getValue());
                digests.append(name).append(ArchiveWriter.sha256Hex(Files.readAllBytes(file.getValue()))).append('\n');
            }
            for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
                digests.append(entry.getKey()).append(ArchiveWriter.sha256Hex(entry.getValue())).append('\n');
            }
            String build = pack.name + " " + ArchiveWriter.sha256Hex(ArchiveWriter.utf8(digests.toString())).substring(0, 12);
            entries.put(HostStarter.JAVA, ArchiveWriter.utf8(String.valueOf(pack.least)));
            entries.put(HostStarter.LIST, ArchiveWriter.utf8(build + "\n" + list));
            entries.put(HostStarter.EXTRA + "list", ArchiveWriter.utf8(extra.toString()));
        }
        entries.put("META-INF/MANIFEST.MF", ArchiveWriter.utf8(
                "Manifest-Version: 1.0\r\nMain-Class: lazuria.tools.installer.HostStarter\r\n\r\n"));
        ArchiveWriter.writeZip(outputJar, entries, files);
        return outputJar;
    }
}
