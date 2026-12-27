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
import java.util.List;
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
        return read(in, label, null);
    }

    /** {@link #read(InputStream, String)}, adding each entry name to {@code stored} in the order the archive stores it. */
    public static TreeMap<String, byte[]> read(InputStream in, String label, List<String> stored) throws IOException {
        TreeMap<String, byte[]> entries = new TreeMap<>();
        ZipInputStream zip = new ZipInputStream(in);
        for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
            if (!entry.isDirectory() && entries.put(entry.getName(), drain(zip)) != null) {
                throw new IOException(label + ": duplicate entry " + entry.getName());
            }
            if (!entry.isDirectory() && stored != null) {
                stored.add(entry.getName());
            }
        }
        return entries;
    }

    /** Writes the entries in name order with fixed timestamps, through a temporary file. */
    public static void write(Path target, Map<String, byte[]> entries) throws IOException {
        write(target, entries, null);
    }

    /**
     * Writes the entries named in {@code order} first, in that order, then the rest in name order,
     * with fixed timestamps, through a temporary file. Code that walks an archive (a mod loader
     * reading its own archive) sees the entries in this order.
     */
    public static void write(Path target, Map<String, byte[]> entries, List<String> order) throws IOException {
        Files.createDirectories(target.toAbsolutePath().getParent());
        Path temporary = target.resolveSibling(target.getFileName() + ".tmp");
        try (OutputStream file = Files.newOutputStream(temporary);
                ZipOutputStream zip = new ZipOutputStream(file)) {
            for (String name : ordered(entries, order)) {
                ZipEntry zipEntry = new ZipEntry(name);
                zipEntry.setTime(FIXED_TIME);
                zip.putNextEntry(zipEntry);
                zip.write(entries.get(name));
                zip.closeEntry();
            }
        }
        Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
    }

    /** The names of {@code entries}: those {@code order} lists, in its order, then the rest sorted. */
    public static List<String> ordered(Map<String, byte[]> entries, List<String> order) {
        java.util.LinkedHashSet<String> out = new java.util.LinkedHashSet<>();
        if (order != null) {
            for (String name : order) {
                if (entries.containsKey(name)) {
                    out.add(name);
                }
            }
        }
        out.addAll(new TreeMap<>(entries).navigableKeySet());
        return new java.util.ArrayList<>(out);
    }

    public static byte[] drain(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        for (int n = in.read(buffer); n >= 0; n = in.read(buffer)) {
            out.write(buffer, 0, n);
        }
        return out.toByteArray();
    }

    /** A file's SHA-256, read through a buffer. */
    public static String sha256(Path file) throws IOException {
        try (InputStream in = new java.security.DigestInputStream(Files.newInputStream(file),
                MessageDigest.getInstance("SHA-256"))) {
            byte[] buffer = new byte[1 << 16];
            while (in.read(buffer) >= 0) {
                continue;
            }
            return hex(((java.security.DigestInputStream) in).getMessageDigest().digest());
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    public static String sha256(byte[] bytes) {
        try {
            return hex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private static String hex(byte[] digest) {
        StringBuilder hex = new StringBuilder(64);
        for (byte b : digest) {
            hex.append(Character.forDigit((b >> 4) & 15, 16)).append(Character.forDigit(b & 15, 16));
        }
        return hex.toString();
    }
}
