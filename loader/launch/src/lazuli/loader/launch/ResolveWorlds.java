package lazuli.loader.launch;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Stream;
import java.util.zip.GZIPInputStream;

/**
 * Saved content is never dropped silently by the same-mod rule ({@link ResolveMods}): a world under
 * {@code saves/} that holds a blocked archive's blocks or items refuses the launch, naming them. A StationAPI
 * world names each block and item: a StationAPI mod's under its id ({@code aether:...}), a classic or 1.2.5
 * mod's as {@code modloader:<kind>_<number>}, by the numbers the last launch's record gave that mod. A world
 * StationAPI did not save keeps numbers only: it is refused when the record gave the blocked mod any.
 */
final class ResolveWorlds {
    private ResolveWorlds() {
    }

    static void refuseHeld(Path gameDir, ResolveMods mods) throws IOException {
        Map<String, String> numbered = numbered(gameDir, mods);
        Map<String, String> namespaces = new TreeMap<>();
        for (ResolveModFiles file : mods.files) {
            if (file.fabricId != null && mods.blocked.containsKey(file.archive)) {
                namespaces.put(file.fabricId, file.archive);
            } else if (file.ecosystem.equals("classic") && mods.blocked.containsKey(file.archive)) {
                // a classic mod's numbers name no owner in the world or the record: a world it may have run in
                numbered.put("its numbers", file.archive);
            }
        }
        Path saves = gameDir.resolve("saves");
        if ((namespaces.isEmpty() && numbered.isEmpty()) || !Files.isDirectory(saves)) {
            return;
        }
        try (DirectoryStream<Path> worlds = Files.newDirectoryStream(saves)) {
            for (Path world : worlds) {
                if (Files.isRegularFile(world.resolve("level.dat"))) {
                    check(gameDir, world, namespaces, numbered, mods);
                }
            }
        }
    }

    private static void check(Path gameDir, Path world, Map<String, String> namespaces, Map<String, String> numbered,
            ResolveMods mods) throws IOException {
        TreeMap<String, String> held = new TreeMap<>();
        boolean station = contains(read(world.resolve("level.dat"), true), "stationapi:");
        numbered.forEach((name, archive) -> {
            if (!station || !name.startsWith("modloader:")) {
                held.put(name, archive);
            }
        });
        if (station) {
            List<Path> files;
            try (Stream<Path> walk = Files.walk(world)) {
                files = walk.filter(Files::isRegularFile).sorted().collect(java.util.stream.Collectors.toList());
            }
            for (Path file : files) {
                String name = file.getFileName().toString();
                if (name.endsWith(".mcr") || name.endsWith(".mca")) {
                    for (byte[] chunk : chunks(Files.readAllBytes(file))) {
                        names(chunk, namespaces, numbered, held);
                    }
                } else if (name.endsWith(".dat")) {
                    names(read(file, true), namespaces, numbered, held);
                }
            }
        }
        Map<String, TreeSet<String>> byArchive = new TreeMap<>();
        held.forEach((name, archive) -> byArchive.computeIfAbsent(archive, k -> new TreeSet<>()).add(name));
        for (Map.Entry<String, TreeSet<String>> e : byArchive.entrySet()) {
            String mod = mods.blocked.get(e.getKey());
            String verb = station && !e.getValue().contains("its numbers") ? "holds " : "may hold ";
            List<String> some = new ArrayList<>(e.getValue()).subList(0, Math.min(4, e.getValue().size()));
            mods.refusals.add(new String[] {"mods.same-mod-world", gameDir.relativize(world).toString(),
                    verb + mod + "'s blocks, items or entities (" + String.join(" ", some)
                    + (e.getValue().size() > some.size() ? " ..." : "") + ") from " + e.getKey()
                    + ", which this launch does not load; keep that copy with [mods.prefer] in lazuria.toml"});
        }
    }

    /** {@code modloader:<kind>_<number>} of each number the last launch's record gave a blocked 1.2.5 mod. */
    private static Map<String, String> numbered(Path gameDir, ResolveMods mods) throws IOException {
        Map<String, String> out = new TreeMap<>();
        Map<String, String> owners = new TreeMap<>();
        for (ResolveModFiles file : mods.files) {
            if (mods.blocked.containsKey(file.archive)) {
                file.modClasses.forEach(c -> owners.put(c, file.archive));
            }
        }
        Path record = gameDir.resolve(ResolveIds.RECORD_FILE);
        if (owners.isEmpty() || !Files.isRegularFile(record)) {
            return out;
        }
        for (String line : Files.readAllLines(record, StandardCharsets.UTF_8)) {
            String[] part = line.split(" ");
            if (part.length == 3 && part[2].startsWith("bridge-1.2.5:")) {
                String owner = part[2].substring("bridge-1.2.5:".length());
                owner = owner.substring(owner.lastIndexOf('.') + 1);
                if (owners.containsKey(owner)) {
                    out.put("modloader:" + part[0] + "_" + part[1], owners.get(owner));
                }
            }
        }
        return out;
    }

    /** The names in an NBT byte array that a blocked archive owns, each with that archive. */
    static void names(byte[] nbt, Map<String, String> namespaces, Map<String, String> numbered,
            Map<String, String> held) {
        for (int colon = 0; colon < nbt.length; colon++) {
            if (nbt[colon] != ':') {
                continue;
            }
            int start = colon;
            while (start > 0 && identifier(nbt[start - 1])) {
                start--;
            }
            // the string's two length bytes precede it; a low length byte can look like a name's character
            int length = -1;
            for (int s = start; s <= start + 1 && s < colon && length < 0; s++) {
                int n = s >= 2 && nbt[s - 2] == 0 ? nbt[s - 1] & 255 : -1; // names are shorter than 256
                if (n > colon - s && s + n <= nbt.length) {
                    start = s;
                    length = n;
                }
            }
            if (length < 0) {
                continue;
            }
            String namespace = new String(nbt, start, colon - start, StandardCharsets.ISO_8859_1);
            String name = new String(nbt, start, length, StandardCharsets.ISO_8859_1);
            if (namespaces.containsKey(namespace)) {
                held.put(name, namespaces.get(namespace));
            } else if (numbered.containsKey(name)) {
                held.put(name, numbered.get(name));
            }
        }
    }

    private static boolean identifier(byte b) {
        return (b >= 'a' && b <= 'z') || (b >= '0' && b <= '9') || b == '_' || b == '-' || b == '.';
    }

    /** Each chunk of a region file, inflated. */
    private static List<byte[]> chunks(byte[] region) throws IOException {
        List<byte[]> out = new ArrayList<>();
        for (int i = 0; i + 4 <= Math.min(4096, region.length); i += 4) {
            int offset = (((region[i] & 255) << 16) | ((region[i + 1] & 255) << 8) | (region[i + 2] & 255)) * 4096;
            if (offset == 0 || offset + 5 > region.length) {
                continue;
            }
            int length = ((region[offset] & 255) << 24) | ((region[offset + 1] & 255) << 16)
                    | ((region[offset + 2] & 255) << 8) | (region[offset + 3] & 255);
            if (length < 1 || offset + 4 + length > region.length) {
                continue;
            }
            try {
                out.add(region[offset + 4] == 1
                        ? all(new GZIPInputStream(new java.io.ByteArrayInputStream(region, offset + 5, length - 1)))
                        : zlib(region, offset + 5, length - 1));
            } catch (IOException | java.util.zip.DataFormatException damaged) {
                // a chunk the game could not read either
            }
        }
        return out;
    }

    /** A region chunk's zlib stream, inflated. */
    private static byte[] zlib(byte[] bytes, int offset, int length) throws java.util.zip.DataFormatException {
        java.util.zip.Inflater inflater = new java.util.zip.Inflater();
        inflater.setInput(bytes, offset, length);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[65536];
        while (!inflater.finished() && !inflater.needsInput()) {
            out.write(buffer, 0, inflater.inflate(buffer));
        }
        inflater.end();
        return out.toByteArray();
    }

    private static byte[] read(Path file, boolean gzip) throws IOException {
        try (InputStream in = gzip ? new GZIPInputStream(Files.newInputStream(file)) : Files.newInputStream(file)) {
            return all(in);
        } catch (java.util.zip.ZipException notGzip) {
            return Files.readAllBytes(file);
        }
    }

    private static byte[] all(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[65536];
        for (int n = in.read(buffer); n >= 0; n = in.read(buffer)) {
            out.write(buffer, 0, n);
        }
        return out.toByteArray();
    }

    private static boolean contains(byte[] bytes, String text) {
        return new String(bytes, StandardCharsets.ISO_8859_1).contains(text);
    }
}
