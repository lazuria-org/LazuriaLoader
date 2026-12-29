package lazuria.tools.installer;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** The class path of a host's folder: the loader's jars, the pinned libraries, a pack's own ones and the official game. */
final class HostLibraries {
    private static final String CLIENT = "versions/b1.7.3/b1.7.3.jar";
    private static final String STORE = "libraries/com/mojang/minecraft/b1.7.3/minecraft-b1.7.3-client.jar";
    private static final String OBJECT = "/v1/objects/43db9b498cb67058d2e12d394e6507722e71bb45/client.jar";
    private static final List<String> LIBRARIES = Arrays.asList("lwjgl", "fabric-loader", "asm", "asm-tree", "asm-commons",
            "asm-analysis", "asm-util", "mixin", "calamus");

    private HostLibraries() {
    }

    static List<Path> put(Path dir) throws IOException {
        DepsManifest deps = DepsManifest.load(null);
        Path libs = Files.createDirectories(dir.resolve("host-libraries"));
        List<Path> out = new ArrayList<Path>();
        out.add(own(deps, libs, "lazuria-loader-nullgl-")); // before LWJGL: it stands in for the window
        out.add(own(deps, libs, "lazuria-loader-launch-"));
        for (String key : LIBRARIES) {
            DepsManifest.Entry entry = deps.get(key);
            Path file = libs.resolve(entry.fileName);
            if (!Files.isRegularFile(file) || !entry.sha256.equals(ArchiveWriter.sha256Hex(Files.readAllBytes(file)))) {
                System.out.println("[host] Fetching " + entry.url);
                Files.deleteIfExists(file);
                Files.write(file, deps.resolveDepBytes(key, new ArrayList<Path>(), true));
            }
            out.add(file);
        }
        try (InputStream in = HostStarter.class.getResourceAsStream("/" + HostStarter.EXTRA + "list")) {
            for (String name : in == null ? new String[0]
                    : new String(ArchiveWriter.readAll(in), StandardCharsets.UTF_8).split("\n")) {
                if (!name.isEmpty()) {
                    try (InputStream jar = HostStarter.class.getResourceAsStream("/" + HostStarter.EXTRA + name)) {
                        Files.copy(jar, libs.resolve(name), StandardCopyOption.REPLACE_EXISTING);
                    }
                    out.add(libs.resolve(name));
                }
            }
        }
        out.add(game(dir, System.getProperty("user.home"), System.getenv("APPDATA")));
        String mod = "lazuria-loader-b1.7.3-client-" + DepsManifest.LOADER_VERSION + ".jar";
        Path loader = Files.createDirectories(dir.resolve("mods")).resolve(mod);
        byte[] ours = deps.readPackagedLoaderJar(mod);
        if (!Files.exists(loader)) {
            Files.write(loader, ours);
        } else if (!Arrays.equals(ours, Files.readAllBytes(loader))) {
            throw new IOException("mods/" + mod + " is of another build than this jar. Take both from the same download.");
        }
        return out;
    }

    private static Path own(DepsManifest deps, Path libs, String name) throws IOException {
        String file = name + DepsManifest.LOADER_VERSION + ".jar";
        return Files.write(libs.resolve(file), deps.readPackagedLoaderJar(file));
    }

    /** The official client: kept in the folder, a launcher's, or fetched once from Mojang. No jar of ours ships it. */
    static Path game(Path dir, String home, String appData) throws IOException {
        Path kept = dir.resolve(CLIENT);
        List<Path> places = new ArrayList<Path>(Arrays.asList(kept, Paths.get(home, ".minecraft").resolve(CLIENT),
                Paths.get(home, ".local/share/PrismLauncher").resolve(STORE),
                Paths.get(home, "Library/Application Support/minecraft").resolve(CLIENT),
                Paths.get(home, "Library/Application Support/PrismLauncher").resolve(STORE)));
        if (appData != null && !appData.isEmpty()) {
            places.add(Paths.get(appData, ".minecraft").resolve(CLIENT));
            places.add(Paths.get(appData, "PrismLauncher").resolve(STORE));
        }
        for (Path place : places) {
            if (Files.isRegularFile(place)
                    && DepsManifest.OFFICIAL_CLIENT_SHA256.equals(ArchiveWriter.sha256Hex(Files.readAllBytes(place)))) {
                return place;
            }
        }
        IOException last = null;
        for (String server : new String[] {"https://piston-data.mojang.com", "https://launcher.mojang.com"}) {
            try {
                System.out.println("[host] Fetching Minecraft Beta 1.7.3 from Mojang, once: " + server + OBJECT);
                byte[] jar = DepsManifest.fetchUrl(server + OBJECT);
                if (DepsManifest.OFFICIAL_CLIENT_SHA256.equals(ArchiveWriter.sha256Hex(jar))) {
                    Files.createDirectories(kept.getParent());
                    return Files.write(kept, jar);
                }
                last = new IOException("what came is not the official file");
            } catch (IOException error) {
                last = error;
            }
        }
        throw new IOException("Minecraft Beta 1.7.3 could not be fetched (" + last + "). Start Beta 1.7.3 once in your"
                + " launcher, or put its client jar at " + kept + ", and start again.");
    }
}
