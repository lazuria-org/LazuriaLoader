package lazuria.tools.installer;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Loads pinned coordinates, SHA-256 digests, and license assets for Lazuria loader installers. */
final class DepsManifest {
    static final String LOADER_VERSION = "0.1.0";
    static final String MINECRAFT_VERSION = "b1.7.3";
    static final String OFFICIAL_SERVER_SHA256 =
            "033a127e4a25a60b038f15369c89305a3d53752242a1cff11ae964954e79ba4d";
    static final String OFFICIAL_CLIENT_SHA256 =
            "af1fa04b8006d3ef78c7e24f8de4aa56f439a74d7f314827529062d5bab6db4c";

    static final class Entry {
        final String key;
        final String fileName;
        final String sha256;
        final String url;

        Entry(String key, String fileName, String sha256, String url) {
            this.key = key;
            this.fileName = fileName;
            this.sha256 = sha256;
            this.url = url;
        }
    }

    private final Map<String, Entry> entries;
    private final Path repoRoot;
    /** The manifest as it was read. */
    final String text;

    private DepsManifest(Map<String, Entry> entries, Path repoRoot, String text) {
        this.entries = entries;
        this.text = text;
        this.repoRoot = repoRoot;
    }

    static DepsManifest load(Path repoRoot) throws IOException {
        String text = readResourceOrFile(
                "/lazuria-installer/deps.properties",
                repoRoot != null ? repoRoot.resolve("build/deps.properties") : null);
        Map<String, Entry> parsed = new LinkedHashMap<String, Entry>();
        for (String raw : text.split("\\r?\\n")) {
            String line = raw.trim();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            int eq = line.indexOf('=');
            if (eq <= 0) {
                throw new IOException("invalid deps.properties line: " + line);
            }
            String key = line.substring(0, eq).trim();
            String[] parts = line.substring(eq + 1).trim().split("\\s+");
            if (parts.length != 3) {
                throw new IOException("expected '<file> <sha256> <url>' for " + key);
            }
            parsed.put(key, new Entry(key, parts[0], parts[1], parts[2]));
        }
        if (!parsed.containsKey("asm-util")) {
            parsed.put("asm-util", new Entry(
                    "asm-util",
                    "asm-util-9.10.1.jar",
                    "1bb99d091fba2597dc6d51193e9bbcf0d8447e7ed96bd8f0198b18152f09655c",
                    "https://repo1.maven.org/maven2/org/ow2/asm/asm-util/9.10.1/asm-util-9.10.1.jar"));
        }
        return new DepsManifest(parsed, repoRoot, text);
    }

    Entry get(String key) throws IOException {
        Entry entry = entries.get(key);
        if (entry == null) {
            throw new IOException("missing dependency pin: " + key);
        }
        return entry;
    }

    byte[] readNotices() throws IOException {
        return readResourceOrFileBytes(
                "/META-INF/NOTICES",
                repoRoot != null ? repoRoot.resolve("src/tools/installer/NOTICES") : null);
    }

    byte[] readLicense() throws IOException {
        return readResourceOrFileBytes(
                "/META-INF/LICENSE",
                repoRoot != null ? repoRoot.resolve("LICENSE") : null);
    }

    byte[] readPackagedLoaderJar(String jarName) throws IOException {
        byte[] raw = readResourceOrFileBytes(
                "/lazuria-installer/jars/" + jarName,
                repoRoot != null ? repoRoot.resolve("target/loader/dist").resolve(jarName) : null);
        return ArchiveWriter.augmentLoaderJar(raw, readNotices(), readLicense());
    }

    byte[] resolveDepBytes(String key, List<Path> searchDirs, boolean allowDownload) throws IOException {
        Entry entry = get(key);
        for (Path dir : searchDirs) {
            if (dir == null) {
                continue;
            }
            Path candidate = dir.resolve(entry.fileName);
            if (Files.isRegularFile(candidate)) {
                byte[] bytes = Files.readAllBytes(candidate);
                String actual = ArchiveWriter.sha256Hex(bytes);
                if (!entry.sha256.equals(actual)) {
                    throw new IOException(
                            "SHA-256 mismatch for " + candidate + ": got " + actual + ", expected " + entry.sha256);
                }
                return bytes;
            }
        }
        if (!allowDownload || "-".equals(entry.url)) {
            throw new IOException("missing pinned dependency " + entry.fileName
                    + " (expected SHA-256 " + entry.sha256 + "); supply --deps-dir or --fetch");
        }
        byte[] downloaded = fetchUrl(entry.url);
        String actual = ArchiveWriter.sha256Hex(downloaded);
        if (!entry.sha256.equals(actual)) {
            throw new IOException(
                    "downloaded " + entry.url + " SHA-256 mismatch: got " + actual + ", expected " + entry.sha256);
        }
        return downloaded;
    }

    static byte[] fetchUrl(String urlText) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlText).openConnection();
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(30000);
        conn.setRequestProperty("User-Agent", "LazuriaLoaderInstaller/" + LOADER_VERSION);
        int code = conn.getResponseCode();
        if (code < 200 || code >= 300) {
            throw new IOException("HTTP " + code + " fetching " + urlText);
        }
        try (InputStream in = conn.getInputStream()) {
            return ArchiveWriter.readAll(in);
        }
    }

    private static String readResourceOrFile(String resource, Path fallback) throws IOException {
        return new String(readResourceOrFileBytes(resource, fallback), StandardCharsets.UTF_8);
    }

    private static byte[] readResourceOrFileBytes(String resource, Path fallback) throws IOException {
        try (InputStream in = DepsManifest.class.getResourceAsStream(resource)) {
            if (in != null) {
                return ArchiveWriter.readAll(in);
            }
        }
        if (fallback != null && Files.isRegularFile(fallback)) {
            return Files.readAllBytes(fallback);
        }
        throw new IOException("missing resource " + resource + (fallback != null ? " and " + fallback : ""));
    }
}
