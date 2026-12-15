package lazuli.loader.adapter.stationapi.bridge;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Writes the mods folder Fabric reads when StationAPI archives are present: each Fabric archive of
 * {@code mods/} under its own file name, a Babric one remapped to Calamus gen2, any other as it is.
 * {@value #REPORT} lists each archive with its input and output SHA-256, what was done and how many
 * entries were rewritten. An archive whose input, mappings and remap revision did not change since the
 * last launch keeps its earlier output. Outputs are written through a sibling file, so a reader never sees half an
 * archive, and an archive no longer in {@code mods/} leaves the folder.
 */
public final class ModsBridge {
    public static final String REPORT = "bridge.report";
    /**
     * Report format 1. {@code remap-N} is raised whenever the remapper writes other bytes for the same
     * input, so an archive bridged by an older loader is bridged again instead of kept.
     */
    static final String HEADER = "lazuli-bridge 1 remap-2 babric-intermediary calamus-gen2 ";

    private ModsBridge() {
    }

    /** One archive: its file name, what the bridge did ({@code bridged}, {@code kept} or {@code as-is}). */
    public static final class Entry {
        public final String file;
        public final String action;
        public final String inputSha256;
        public final String outputSha256;
        public final int rewritten;

        Entry(String file, String action, String inputSha256, String outputSha256, int rewritten) {
            this.file = file;
            this.action = action;
            this.inputSha256 = inputSha256;
            this.outputSha256 = outputSha256;
            this.rewritten = rewritten;
        }

        String line() {
            return file + " " + action + " " + inputSha256 + " " + outputSha256 + " " + rewritten;
        }
    }

    /**
     * Bridges {@code archives} into {@code output}: {@code babric} names the ones to remap, the rest are
     * copied. {@code mappingsId} identifies the mappings (their hash); {@code mappings} is only joined
     * when an archive needs remapping.
     */
    public static List<Entry> prepare(List<Path> archives, Set<Path> babric, Path output, String mappingsId,
            Supplier<BridgeMappings> mappings) throws IOException {
        Files.createDirectories(output);
        Map<String, String[]> earlier = earlier(output.resolve(REPORT), mappingsId);
        ArchiveRemapper remapper = null;
        List<Entry> entries = new ArrayList<>();
        Set<String> kept = new HashSet<>();
        for (Path archive : archives) {
            String file = archive.getFileName().toString();
            String input = sha256(archive);
            kept.add(file);
            Path target = output.resolve(file);
            String[] before = earlier.get(file);
            if (before != null && before[0].equals(input) && Files.isRegularFile(target)
                    && sha256(target).equals(before[1])) {
                entries.add(new Entry(file, babric.contains(archive) ? "kept" : "as-is", input, before[1],
                        Integer.parseInt(before[2])));
                continue;
            }
            Path staging = target.resolveSibling(file + ".part");
            if (!babric.contains(archive)) {
                Files.copy(archive, staging, StandardCopyOption.REPLACE_EXISTING);
                Files.move(staging, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                entries.add(new Entry(file, "as-is", input, input, 0));
                continue;
            }
            if (remapper == null) {
                remapper = new ArchiveRemapper(mappings.get());
            }
            ArchiveRemapper.Result result = remapper.remap(archive, staging, file);
            Files.move(staging, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            entries.add(new Entry(file, "bridged", input, sha256(target), result.rewritten.size()));
        }
        removeStale(output, kept);
        StringBuilder report = new StringBuilder(HEADER).append(mappingsId).append('\n');
        for (Entry entry : entries) {
            report.append(entry.line()).append('\n');
        }
        if (remapper != null) {
            for (String token : remapper.names().unknownMembers()) {
                report.append("unknown-member ").append(token).append('\n');
            }
        }
        write(output.resolve(REPORT), report.toString().getBytes(StandardCharsets.UTF_8));
        return entries;
    }

    /** The earlier report's {@code file -> [input, output, rewritten]}, empty when the mappings changed. */
    private static Map<String, String[]> earlier(Path report, String mappingsId) throws IOException {
        Map<String, String[]> out = new HashMap<>();
        if (!Files.isRegularFile(report)) {
            return out;
        }
        List<String> lines = Files.readAllLines(report, StandardCharsets.UTF_8);
        if (lines.isEmpty() || !lines.get(0).equals(HEADER + mappingsId)) {
            return out;
        }
        for (String line : lines.subList(1, lines.size())) {
            String[] part = line.split(" ");
            int n = part.length;
            if (n >= 5 && !part[0].startsWith("unknown-")) {  // a file name may hold spaces
                String file = String.join(" ", java.util.Arrays.copyOfRange(part, 0, n - 4));
                out.put(file, new String[] {part[n - 3], part[n - 2], part[n - 1]});
            }
        }
        return out;
    }

    /** A mod removed from {@code mods/} must not stay loadable. */
    private static void removeStale(Path output, Set<String> kept) throws IOException {
        List<Path> stale = new ArrayList<>();
        try (DirectoryStream<Path> listing = Files.newDirectoryStream(output, "*.{jar,zip}")) {
            for (Path archive : listing) {
                if (!kept.contains(archive.getFileName().toString())) {
                    stale.add(archive);
                }
            }
        }
        for (Path archive : stale) {
            Files.delete(archive);
        }
    }

    private static void write(Path target, byte[] bytes) throws IOException {
        Path staging = target.resolveSibling(target.getFileName() + ".part");
        Files.write(staging, bytes);
        Files.move(staging, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }

    /** A file's SHA-256, read through a buffer: a large archive is never held whole. */
    static String sha256(Path file) throws IOException {
        try (java.io.InputStream in = new java.security.DigestInputStream(Files.newInputStream(file),
                MessageDigest.getInstance("SHA-256"))) {
            byte[] buffer = new byte[1 << 16];
            while (in.read(buffer) >= 0) {
                continue;
            }
            return hex(((java.security.DigestInputStream) in).getMessageDigest().digest());
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException(error);
        }
    }

    public static String sha256(byte[] bytes) {
        try {
            return hex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException(error);
        }
    }

    private static String hex(byte[] digest) {
        StringBuilder hex = new StringBuilder();
        for (byte b : digest) {
            hex.append(String.format("%02x", b & 0xff));
        }
        return hex.toString();
    }
}
