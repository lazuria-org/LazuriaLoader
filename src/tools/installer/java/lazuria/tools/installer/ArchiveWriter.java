package lazuria.tools.installer;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Enumeration;
import java.util.Map;
import java.util.TreeMap;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.jar.JarOutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Reproducible archive, digest, and notice-injection routines for Lazuria installer outputs. */
final class ArchiveWriter {
    private static final long FIXED_EPOCH_MS = 318211200000L;

    private ArchiveWriter() {
    }

    static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int n;
        while ((n = in.read(buffer)) >= 0) {
            out.write(buffer, 0, n);
        }
        return out.toByteArray();
    }

    static String sha256Hex(byte[] data) throws IOException {
        return digestHex("SHA-256", data);
    }

    static String sha1Hex(byte[] data) throws IOException {
        return digestHex("SHA-1", data);
    }

    private static String digestHex(String algorithm, byte[] data) throws IOException {
        try {
            byte[] digest = MessageDigest.getInstance(algorithm).digest(data);
            char[] hex = "0123456789abcdef".toCharArray();
            char[] out = new char[digest.length * 2];
            for (int i = 0; i < digest.length; i++) {
                int v = digest[i] & 0xFF;
                out[i * 2] = hex[v >>> 4];
                out[i * 2 + 1] = hex[v & 0x0F];
            }
            return new String(out);
        } catch (NoSuchAlgorithmException error) {
            throw new IOException("missing digest algorithm: " + algorithm, error);
        }
    }

    static byte[] augmentLoaderJar(byte[] originalJarBytes, byte[] notices, byte[] license)
            throws IOException {
        Path tempJar = Files.createTempFile("lazuria-jar-", ".jar");
        try {
            Files.write(tempJar, originalJarBytes);
            TreeMap<String, byte[]> entries = new TreeMap<String, byte[]>();
            try (JarFile jar = new JarFile(tempJar.toFile())) {
                Enumeration<JarEntry> enumeration = jar.entries();
                while (enumeration.hasMoreElements()) {
                    JarEntry entry = enumeration.nextElement();
                    if (entry.isDirectory()) {
                        continue;
                    }
                    try (InputStream in = jar.getInputStream(entry)) {
                        entries.put(entry.getName(), readAll(in));
                    }
                }
            }
            entries.put("META-INF/NOTICES", notices);
            entries.put("META-INF/LICENSE", license);
            ByteArrayOutputStream outBytes = new ByteArrayOutputStream();
            try (JarOutputStream out = new JarOutputStream(outBytes)) {
                byte[] manifest = entries.remove("META-INF/MANIFEST.MF");
                if (manifest != null) {
                    writeEntry(out, new JarEntry("META-INF/MANIFEST.MF"), manifest);
                }
                for (Map.Entry<String, byte[]> e : entries.entrySet()) {
                    writeEntry(out, new JarEntry(e.getKey()), e.getValue());
                }
            }
            return outBytes.toByteArray();
        } finally {
            Files.deleteIfExists(tempJar);
        }
    }

    static void writeZip(Path target, Map<String, byte[]> entries) throws IOException {
        writeZip(target, entries, new TreeMap<String, Path>());
    }

    /** The zip of {@code entries} and of {@code files}, read one at a time; an entry wins over a file of its name. */
    static void writeZip(Path target, Map<String, byte[]> entries, Map<String, Path> files) throws IOException {
        TreeMap<String, Object> sorted = new TreeMap<String, Object>(files);
        sorted.putAll(entries);
        if (target.getParent() != null) {
            Files.createDirectories(target.getParent());
        }
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(target))) {
            for (Map.Entry<String, Object> e : sorted.entrySet()) {
                Object value = e.getValue();
                writeEntry(zip, new ZipEntry(e.getKey()), value instanceof Path ? Files.readAllBytes((Path) value)
                        : (byte[]) value);
            }
        }
    }

    static void writeJar(Path target, Map<String, byte[]> entries, byte[] manifest)
            throws IOException {
        TreeMap<String, byte[]> sorted = new TreeMap<String, byte[]>(entries);
        if (target.getParent() != null) {
            Files.createDirectories(target.getParent());
        }
        try (JarOutputStream jar = new JarOutputStream(Files.newOutputStream(target))) {
            if (manifest != null) {
                sorted.remove("META-INF/MANIFEST.MF");
                writeEntry(jar, new JarEntry("META-INF/MANIFEST.MF"), manifest);
            }
            for (Map.Entry<String, byte[]> e : sorted.entrySet()) {
                writeEntry(jar, new JarEntry(e.getKey()), e.getValue());
            }
        }
    }

    static byte[] utf8(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    private static void writeEntry(ZipOutputStream out, ZipEntry entry, byte[] bytes)
            throws IOException {
        entry.setTime(FIXED_EPOCH_MS);
        out.putNextEntry(entry);
        out.write(bytes);
        out.closeEntry();
    }
}
