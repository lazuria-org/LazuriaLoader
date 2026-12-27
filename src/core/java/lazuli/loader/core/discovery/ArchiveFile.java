package lazuli.loader.core.discovery;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.TreeMap;
import lazuli.loader.core.archive.Jars;
import lazuli.loader.spi.Archive;

/**
 * An archive read once into memory, or only listed when Fabric runs it ({@link #listed}). Once the loader has
 * started, the core releases the bytes ({@link #release}): a later read takes the entry from the file again.
 */
public final class ArchiveFile implements Archive {
    private final String fileName;
    private final Path path;
    private final String sha256;
    private final Origin origin;
    private final int order;
    private volatile TreeMap<String, byte[]> entries;
    private final java.util.Set<String> present;
    private java.util.zip.ZipFile file;
    private final List<String> names;
    private final List<String> stored;
    private final Archive source;

    public ArchiveFile(String fileName, Path path, String sha256, Origin origin, int order,
            TreeMap<String, byte[]> entries) {
        this(fileName, path, sha256, origin, order, entries, null);
    }

    public ArchiveFile(String fileName, Path path, String sha256, Origin origin, int order,
            TreeMap<String, byte[]> entries, Archive source) {
        this(fileName, path, sha256, origin, order, entries, source, null);
    }

    /** @param stored the entry names in the order the file stores them; {@code null} for name order */
    public ArchiveFile(String fileName, Path path, String sha256, Origin origin, int order,
            TreeMap<String, byte[]> entries, Archive source, List<String> stored) {
        this.source = source;
        this.fileName = fileName;
        this.path = path;
        this.sha256 = sha256;
        this.origin = origin;
        this.order = order;
        this.entries = entries;
        this.names = Collections.unmodifiableList(new ArrayList<>(entries.keySet()));
        this.present = new java.util.HashSet<>(names);
        this.stored = Collections.unmodifiableList(Jars.ordered(entries, stored));
    }

    /** Reads an archive file from disk. */
    public static ArchiveFile open(Path path, Origin origin, int order) throws IOException {
        byte[] bytes = Files.readAllBytes(path);
        List<String> stored = new ArrayList<>();
        TreeMap<String, byte[]> entries = Jars.read(new java.io.ByteArrayInputStream(bytes), path.toString(), stored);
        return new ArchiveFile(path.getFileName().toString(), path, Jars.sha256(bytes), origin, order, entries, null,
                stored);
    }

    /**
     * An archive Fabric runs, listed without holding its bytes: its names in stored order and its SHA-256, each
     * entry read from the file when asked for. The core reads a few entries of such an archive, and a mod of hundreds
     * of megabytes of models (bTARDIS) would otherwise sit whole in a guest's heap while the loader starts.
     */
    public static ArchiveFile listed(Path path, Origin origin, int order) throws IOException {
        TreeMap<String, byte[]> names = new TreeMap<>();
        List<String> stored = new ArrayList<>();
        try (java.util.zip.ZipInputStream zip = new java.util.zip.ZipInputStream(
                new java.io.BufferedInputStream(Files.newInputStream(path)))) {
            for (java.util.zip.ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                if (!entry.isDirectory() && names.put(entry.getName(), new byte[0]) != null) {
                    throw new IOException(path + ": duplicate entry " + entry.getName());
                }
                if (!entry.isDirectory()) {
                    stored.add(entry.getName());
                }
            }
        }
        ArchiveFile out = new ArchiveFile(path.getFileName().toString(), path, Jars.sha256(path), origin, order, names,
                null, stored);
        out.entries = null;
        return out;
    }

    @Override
    public String fileName() {
        return fileName;
    }

    @Override
    public Path path() {
        return path;
    }

    @Override
    public String sha256() {
        return sha256;
    }

    @Override
    public Origin origin() {
        return origin;
    }

    @Override
    public int order() {
        return order;
    }

    @Override
    public List<String> entries() {
        return names;
    }

    @Override
    public List<String> entryOrder() {
        return stored;
    }

    @Override
    public Archive derivedFrom() {
        return source;
    }

    @Override
    public boolean has(String entry) {
        return present.contains(entry);
    }

    @Override
    public byte[] read(String entry) throws IOException {
        TreeMap<String, byte[]> held = entries;
        byte[] bytes = held != null ? held.get(entry) : present.contains(entry) ? fromFile(entry) : null;
        if (bytes == null) {
            throw new FileNotFoundException(fileName + "!" + entry);
        }
        return held != null ? bytes.clone() : bytes;
    }

    /** The entry map itself, for the core's own remapping and packaging, before {@link #release}. */
    public TreeMap<String, byte[]> entryMap() {
        TreeMap<String, byte[]> held = entries;
        if (held == null) {
            throw new IllegalStateException(fileName + ": its entries were released when the loader started");
        }
        return held;
    }

    /**
     * Drops the bytes held in memory when the archive's file is there to read them again: the loader
     * no longer needs them once it has started, and a whole pack's archives would stay in the heap.
     */
    public void release() {
        if (path != null && Files.isRegularFile(path)) {
            entries = null;
        }
    }

    /**
     * One entry out of the archive's file, kept open for the next read (a transform library asks for
     * class after class); the loader's own reader takes a file {@code java.util.zip} refuses.
     */
    private synchronized byte[] fromFile(String entry) throws IOException {
        try {
            if (file == null) {
                file = new java.util.zip.ZipFile(path.toFile());
            }
            java.util.zip.ZipEntry found = file.getEntry(entry);
            if (found != null && !found.isDirectory()) {
                try (java.io.InputStream in = file.getInputStream(found)) {
                    return Jars.drain(in);
                }
            }
        } catch (java.util.zip.ZipException | IllegalArgumentException refused) {
            return Jars.read(path).get(entry);
        }
        return Jars.read(path).get(entry);
    }

    @Override
    public String toString() {
        return fileName + "@" + sha256.substring(0, 12);
    }
}
