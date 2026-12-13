package lazuli.loader.adapter.stationapi.bridge;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.GregorianCalendar;
import java.util.List;
import java.util.Locale;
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
        List<String> order = new ArrayList<>();
        List<String> rewritten = new ArrayList<>();
        List<byte[]> contents = new ArrayList<>();
        boolean changed = false;
        boolean calamus = false;
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(archive))) {
            for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                byte[] bytes = TinyFile.readAll(zip);
                byte[] mapped = bytes;
                String path = entry.getName();
                if (entry.isDirectory()) {
                    mapped = null;
                } else if (path.endsWith(".class")) {
                    ClassFileRemapper.Result result = classes.remap(bytes, name + "!" + path);
                    mapped = result.bytes;
                    calamus |= result.calamus;
                } else if (path.startsWith("META-INF/jars/") && path.endsWith(".jar")) {
                    Result nested = remap(bytes, name + "!" + path);
                    mapped = nested.bytes;
                    calamus |= nested.calamus;
                    rewritten.addAll(nested.rewritten);
                } else if (metadata(path)) {
                    String text = new String(bytes, StandardCharsets.UTF_8);
                    calamus |= NameRemapper.mentionsCalamus(text);
                    String remapped = names.remap(text);
                    mapped = remapped == text ? bytes : remapped.getBytes(StandardCharsets.UTF_8);
                }
                if (mapped != bytes && mapped != null) {
                    rewritten.add(name + "!" + path);
                    changed = true;
                }
                order.add(path);
                contents.add(mapped);
            }
        }
        if (changed && calamus) {
            throw new BridgeException(name + " names both Babric and Calamus classes");
        }
        return new Result(changed ? write(order, contents) : archive, changed, calamus, rewritten);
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

    private static byte[] write(List<String> order, List<byte[]> contents) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(buffer)) {
            for (int index = 0; index < order.size(); index++) {
                String path = order.get(index);
                if (signature(path)) {
                    continue;
                }
                byte[] data = contents.get(index) == null ? new byte[0] : contents.get(index);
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
        return buffer.toByteArray();
    }
}
