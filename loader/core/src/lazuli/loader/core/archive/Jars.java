package lazuli.loader.core.archive;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/** Reads archives into sorted entry maps and writes reproducible ones. */
public final class Jars {
    /** 2020-01-01T00:00:00 UTC. */
    private static final long EPOCH_2020 = 1577836800000L;
    /** The same wall time in the local zone: the entry's DOS time reads 2020-01-01 00:00 everywhere. */
    private static final long FIXED_TIME = EPOCH_2020 - java.util.TimeZone.getDefault().getOffset(EPOCH_2020);

    private Jars() {
    }

    /** Every non-directory entry, by name in {@code String.compareTo} order. A duplicate name fails. */
    public static TreeMap<String, byte[]> read(Path archive) throws IOException {
        try (InputStream in = Files.newInputStream(archive)) {
            return read(in, archive.toString());
        }
    }

    public static TreeMap<String, byte[]> read(InputStream in, String label) throws IOException {
        TreeMap<String, byte[]> entries = new TreeMap<>();
        ZipInputStream zip = new ZipInputStream(in);
        for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
            if (!entry.isDirectory() && entries.put(entry.getName(), drain(zip)) != null) {
                throw new IOException(label + ": duplicate entry " + entry.getName());
            }
        }
        return entries;
    }

    /** Writes the entries in name order with fixed timestamps, through a temporary file. */
    public static void write(Path target, Map<String, byte[]> entries) throws IOException {
        Files.createDirectories(target.toAbsolutePath().getParent());
        Path temporary = target.resolveSibling(target.getFileName() + ".tmp");
        try (OutputStream file = Files.newOutputStream(temporary);
                ZipOutputStream zip = new ZipOutputStream(file)) {
            TreeMap<String, byte[]> sorted = new TreeMap<>(entries);
            for (String name : sorted.navigableKeySet()) {
                ZipEntry zipEntry = new ZipEntry(name);
                zipEntry.setTime(FIXED_TIME);
                zip.putNextEntry(zipEntry);
                zip.write(sorted.get(name));
                zip.closeEntry();
            }
        }
        Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
    }

    public static byte[] drain(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        for (int n = in.read(buffer); n >= 0; n = in.read(buffer)) {
            out.write(buffer, 0, n);
        }
        return out.toByteArray();
    }

    public static String sha256(byte[] bytes) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(bytes);
            StringBuilder hex = new StringBuilder(64);
            for (byte b : digest) {
                hex.append(Character.forDigit((b >> 4) & 15, 16)).append(Character.forDigit(b & 15, 16));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
