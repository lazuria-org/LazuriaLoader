package lazuli.loader.launch;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.ServiceLoader;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * A step that runs in the launcher before Fabric Loader discovers mods: an adapter that owns an
 * archive in {@code mods/} the way the original launch does (not as a Fabric mod) withholds it from
 * Fabric's discovery here. Steps are the launcher's own ({@link AgentSpecialMods}) and any
 * {@link ServiceLoader} provider on the launch class path. Withheld archives leave Fabric's mod set
 * by their {@code fabric.mod.json} id ({@code fabric.debug.disableModIds}), and the adapters find them in
 * the system property {@value #WITHHELD} ({@code owner=path}, separated by the path separator).
 */
public interface PreDiscovery {
    String WITHHELD = "lazuli.loader.launch.withheld";

    /** Looks at the instance before discovery. */
    void prepare(Plan plan) throws IOException;

    /** The instance as discovery will see it, and what the steps withhold. */
    final class Plan {
        private final Path gameDir;
        private final boolean server;
        private final Map<Path, String> withheld = new LinkedHashMap<>();

        Plan(Path gameDir, boolean server) {
            this.gameDir = gameDir;
            this.server = server;
        }

        public Path gameDir() {
            return gameDir;
        }

        public boolean server() {
            return server;
        }

        /** The archives in {@code mods/} the resolver's plan loads, sorted by name. */
        public List<Path> mods() throws IOException {
            List<Path> out = new ArrayList<>();
            Path dir = gameDir.resolve("mods");
            if (Files.isDirectory(dir)) {
                try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir, "*.{jar,zip}")) {
                    for (Path p : stream) {
                        if (!ResolveMods.isBlocked(p)) { // the same mod in another ecosystem runs instead
                            out.add(p);
                        }
                    }
                }
            }
            out.sort(null);
            return out;
        }

        /** Keeps an archive away from Fabric's discovery; {@code owner} is the adapter that runs it. */
        public void withhold(Path archive, String owner) {
            withheld.put(archive.toAbsolutePath().normalize(), owner);
        }
    }

    /** Runs every step and applies what they withheld. */
    static void run(Path gameDir, boolean server) throws IOException {
        Plan plan = new Plan(gameDir, server);
        new AgentSpecialMods().prepare(plan);
        for (PreDiscovery step : ServiceLoader.load(PreDiscovery.class, PreDiscovery.class.getClassLoader())) {
            step.prepare(plan);
        }
        StringBuilder ids = new StringBuilder(System.getProperty("fabric.debug.disableModIds", ""));
        StringBuilder owned = new StringBuilder();
        for (Map.Entry<Path, String> e : plan.withheld.entrySet()) {
            String id = fabricId(e.getKey());
            if (id != null) {
                ids.append(ids.length() == 0 ? "" : ",").append(id);
            }
            owned.append(owned.length() == 0 ? "" : java.io.File.pathSeparator).append(e.getValue()).append('=')
                    .append(e.getKey());
            System.out.println("[lazuli-loader] " + e.getKey().getFileName() + " runs through " + e.getValue()
                    + ", not as a Fabric mod");
        }
        if (ids.length() > 0) {
            System.setProperty("fabric.debug.disableModIds", ids.toString());
        }
        if (owned.length() > 0) {
            System.setProperty(WITHHELD, owned.toString());
        }
    }

    /** The {@code id} of an archive's {@code fabric.mod.json}, or {@code null} when it has none. */
    static String fabricId(Path archive) throws IOException {
        try (ZipFile zip = new ZipFile(archive.toFile())) {
            ZipEntry entry = zip.getEntry("fabric.mod.json");
            if (entry == null) {
                return null;
            }
            byte[] bytes = new byte[(int) entry.getSize()];
            try (java.io.DataInputStream in = new java.io.DataInputStream(zip.getInputStream(entry))) {
                in.readFully(bytes);
            }
            Matcher m = Pattern.compile("\"id\"\\s*:\\s*\"([^\"]+)\"").matcher(new String(bytes, StandardCharsets.UTF_8));
            return m.find() ? m.group(1) : null;
        }
    }
}
