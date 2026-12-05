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

/** An archive read once into memory. */
public final class ArchiveFile implements Archive {
    private final String fileName;
    private final Path path;
    private final String sha256;
    private final Origin origin;
    private final int order;
    private final TreeMap<String, byte[]> entries;
    private final List<String> names;
    private final Archive source;

    public ArchiveFile(String fileName, Path path, String sha256, Origin origin, int order,
            TreeMap<String, byte[]> entries) {
        this(fileName, path, sha256, origin, order, entries, null);
    }

    public ArchiveFile(String fileName, Path path, String sha256, Origin origin, int order,
            TreeMap<String, byte[]> entries, Archive source) {
        this.source = source;
        this.fileName = fileName;
        this.path = path;
        this.sha256 = sha256;
        this.origin = origin;
        this.order = order;
        this.entries = entries;
        this.names = Collections.unmodifiableList(new ArrayList<>(entries.keySet()));
    }

    /** Reads an archive file from disk. */
    public static ArchiveFile open(Path path, Origin origin, int order) throws IOException {
        byte[] bytes = Files.readAllBytes(path);
        TreeMap<String, byte[]> entries = Jars.read(new java.io.ByteArrayInputStream(bytes), path.toString());
        return new ArchiveFile(path.getFileName().toString(), path, Jars.sha256(bytes), origin, order, entries);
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
    public Archive derivedFrom() {
        return source;
    }

    @Override
    public boolean has(String entry) {
        return entries.containsKey(entry);
    }

    @Override
    public byte[] read(String entry) throws IOException {
        byte[] bytes = entries.get(entry);
        if (bytes == null) {
            throw new FileNotFoundException(fileName + "!" + entry);
        }
        return bytes.clone();
    }

    /** The entry map itself, for the core's own remapping and packaging. */
    public TreeMap<String, byte[]> entryMap() {
        return entries;
    }

    @Override
    public String toString() {
        return fileName + "@" + sha256.substring(0, 12);
    }
}
