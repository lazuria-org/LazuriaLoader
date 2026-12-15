package lazuli.loader.adapter.stationapi.bridge;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.GregorianCalendar;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Remaps one mod archive from the Babric intermediary to Calamus gen2: its class files, its Fabric
 * metadata (fabric.mod.json, Mixin configs and refmaps, access wideners) and, recursively, the
 * archives nested under {@code META-INF/jars/}. An archive with nothing to remap is returned as the
 * same bytes, so untouched libraries keep their hash. A rewritten archive is deterministic: entries
 * keep their order, are stored uncompressed and carry one fixed timestamp, so the same input gives
 * the same bytes on any machine. Signature files of a rewritten archive are dropped.
 */
public final class ArchiveRemapper {
    private static final long FIXED_TIME = new GregorianCalendar(1980, 1, 1).getTimeInMillis();

    private final NameRemapper names;
    private final ClassFileRemapper classes;

    public ArchiveRemapper(BridgeMappings mappings) {
        this.names = new NameRemapper(mappings);
        this.classes = new ClassFileRemapper(names);
    }

    /** A remapped archive: its bytes and the entries rewritten in it, nested archives included. */
    public static final class Result {
        public final byte[] bytes;
        public final boolean changed;
        public final boolean calamus;
        public final List<String> rewritten;

        Result(byte[] bytes, boolean changed, boolean calamus, List<String> rewritten) {
            this.bytes = bytes;
            this.changed = changed;
            this.calamus = calamus;
            this.rewritten = rewritten;
        }
    }

    public NameRemapper names() {
        return names;
    }

    public Result remap(byte[] archive, String name) throws IOException {
        Scan scan = scan(() -> new ByteArrayInputStream(archive), name);
        if (!scan.changed) {
            return new Result(archive, false, scan.calamus, scan.rewritten);
        }
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        write(() -> new ByteArrayInputStream(archive), scan, buffer);
        return new Result(buffer.toByteArray(), true, scan.calamus, scan.rewritten);
    }

    /**
     * Remaps a mod archive from a file into {@code target}, with one entry in memory at a time besides the
     * rewritten ones: a mod of hundreds of megabytes of models and textures (bTARDIS) bridges within the
     * launch's heap. The bytes are those {@link #remap(byte[], String)} gives; an archive with nothing to remap
     * is copied. The result carries no bytes.
     */
    public Result remap(Path source, Path target, String name) throws IOException {
        Scan scan = scan(() -> new BufferedInputStream(Files.newInputStream(source)), name);
        if (!scan.changed) {
            Files.copy(source, target, StandardCopyOption.REPLACE_EXISTING);
        } else {
            try (OutputStream out = new BufferedOutputStream(Files.newOutputStream(target))) {
                write(() -> new BufferedInputStream(Files.newInputStream(source)), scan, out);
            }
        }
        return new Result(null, scan.changed, scan.calamus, scan.rewritten);
    }

    /** A source of the archive's bytes that can be read more than once. */
    private interface Source {
        InputStream open() throws IOException;
    }

    /** What a first read of an archive found: its entries in order and the rewritten ones' new bytes. */
    private static final class Scan {
        final List<String> order = new ArrayList<>();
        final Map<Integer, byte[]> mapped = new HashMap<>();
        final Set<Integer> directories = new HashSet<>();
        final List<String> rewritten = new ArrayList<>();
        boolean changed;
        boolean calamus;
    }

    private Scan scan(Source source, String name) throws IOException {
        Scan scan = new Scan();
        try (ZipInputStream zip = new ZipInputStream(source.open())) {
            for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                byte[] bytes = TinyFile.readAll(zip);
                byte[] mapped = bytes;
                String path = entry.getName();
                if (entry.isDirectory()) {
                    mapped = null;
                    scan.directories.add(scan.order.size());
                } else if (path.endsWith(".class")) {
                    ClassFileRemapper.Result result = classes.remap(bytes, name + "!" + path);
                    mapped = result.bytes;
                    scan.calamus |= result.calamus;
                } else if (path.startsWith("META-INF/jars/") && path.endsWith(".jar")) {
                    Result nested = remap(bytes, name + "!" + path);
                    mapped = nested.bytes;
                    scan.calamus |= nested.calamus;
                    scan.rewritten.addAll(nested.rewritten);
                } else if (metadata(path)) {
                    String text = new String(bytes, StandardCharsets.UTF_8);
                    scan.calamus |= NameRemapper.mentionsCalamus(text);
                    String remapped = names.remap(text);
                    mapped = remapped == text ? bytes : remapped.getBytes(StandardCharsets.UTF_8);
                }
                if (mapped != bytes && mapped != null) {
                    scan.rewritten.add(name + "!" + path);
                    scan.mapped.put(scan.order.size(), mapped);
                    scan.changed = true;
                }
                scan.order.add(path);
            }
        }
        if (scan.changed && scan.calamus) {
            throw new BridgeException(name + " names both Babric and Calamus classes");
        }
        return scan;
    }

    /**
     * Fabric metadata that names game classes or members: JSON, access wideners and class tweakers.
     * Extensions are matched in any case ({@code aether.accessWidener}, {@code farn.util.classTweaker}).
     * Assets and data files are not rewritten.
     */
    static boolean metadata(String path) {
        if (path.startsWith("assets/") || path.startsWith("data/") || path.startsWith("META-INF/")) {
            return false;
        }
        String lower = path.toLowerCase(Locale.ROOT);
        return lower.endsWith(".json") || lower.endsWith(".accesswidener") || lower.endsWith(".aw")
                || lower.endsWith(".classtweaker");
    }

    private static boolean signature(String path) {
        String upper = path.toUpperCase(Locale.ROOT);
        return upper.startsWith("META-INF/") && upper.indexOf('/', 9) < 0
                && (upper.endsWith(".SF") || upper.endsWith(".RSA") || upper.endsWith(".DSA") || upper.endsWith(".EC"));
    }

    /** Writes the archive again: entries in their order, stored, with one timestamp; signatures dropped. */
    private static void write(Source source, Scan scan, OutputStream out) throws IOException {
        try (ZipInputStream in = new ZipInputStream(source.open()); ZipOutputStream zip = new ZipOutputStream(out)) {
            int index = 0;
            for (ZipEntry read = in.getNextEntry(); read != null; read = in.getNextEntry(), index++) {
                String path = scan.order.get(index);
                if (signature(path)) {
                    continue;
                }
                byte[] data = scan.directories.contains(index) ? new byte[0]
                        : scan.mapped.containsKey(index) ? scan.mapped.get(index) : TinyFile.readAll(in);
                ZipEntry entry = new ZipEntry(path);
                entry.setTime(FIXED_TIME);
                entry.setMethod(ZipEntry.STORED);
                CRC32 crc = new CRC32();
                crc.update(data);
                entry.setSize(data.length);
                entry.setCompressedSize(data.length);
                entry.setCrc(crc.getValue());
                zip.putNextEntry(entry);
                zip.write(data);
                zip.closeEntry();
            }
        }
    }
}
