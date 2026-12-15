package lazuli.loader.launch;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Which entity and block entity ids a world holds that an archive's classes spell as string literals (the values
 * code passes, as a mod passes the id it registers; a class, method or field name of the same text is not one),
 * read once per archive for one world's ids. An id counts for one copy of a mod only when no other archive of the
 * game folder spells it: a world of a combined pack holds ids of many mods, and an id of another mod that a copy
 * also spells (MineColony's {@code Builder}, which BuildCraft's StationAPI copy spells too) is no evidence of
 * that copy.
 */
final class ResolveSpelled {
    private final Path gameDir;
    private final Set<String> wanted;
    private final Map<Path, Set<String>> read = new HashMap<>();
    private List<Path> archives;

    ResolveSpelled(Path gameDir, Set<String> wanted) {
        this.gameDir = gameDir;
        this.wanted = wanted;
    }

    /** The world's ids an archive's classes spell as literals. */
    Set<String> of(Path archive) throws IOException {
        Set<String> out = read.get(archive);
        if (out == null) {
            out = literals(archive, wanted);
            read.put(archive, out);
        }
        return out;
    }

    /** Whether an archive of the game folder other than {@code copies} spells the id. */
    boolean elsewhere(String id, Collection<Path> copies) throws IOException {
        for (Path archive : archives()) {
            if (!copies.contains(archive) && of(archive).contains(id)) {
                return true;
            }
        }
        return false;
    }

    /** The jar-mods {@code jarmods.list} names and the archives in {@code mods/}. */
    private List<Path> archives() throws IOException {
        if (archives != null) {
            return archives;
        }
        archives = new ArrayList<>();
        Path list = gameDir.resolve("jarmods.list");
        if (Files.isRegularFile(list)) {
            for (String line : Files.readAllLines(list, StandardCharsets.UTF_8)) {
                Path p = gameDir.resolve(line.trim()).normalize();
                if (!line.trim().isEmpty() && !line.trim().startsWith("#") && Files.isRegularFile(p)) {
                    archives.add(p);
                }
            }
        }
        if (Files.isDirectory(gameDir.resolve("mods"))) {
            try (DirectoryStream<Path> mods = Files.newDirectoryStream(gameDir.resolve("mods"))) {
                for (Path p : mods) {
                    String name = p.getFileName().toString();
                    if (Files.isRegularFile(p) && (name.endsWith(".jar") || name.endsWith(".zip"))) {
                        archives.add(p.normalize());
                    }
                }
            }
        }
        return archives;
    }

    /** The string literals of an archive's classes that are among the wanted ones. */
    static Set<String> literals(Path archive, Set<String> wanted) throws IOException {
        Set<String> out = new TreeSet<>();
        if (wanted.isEmpty()) {
            return out;
        }
        try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(archive.toFile())) {
            for (java.util.zip.ZipEntry entry : java.util.Collections.list(zip.entries())) {
                if (entry.getName().endsWith(".class")) {
                    try (InputStream in = zip.getInputStream(entry)) {
                        pool(new java.io.DataInputStream(in), wanted, out);
                    } catch (java.io.EOFException cut) {
                        // no class file: nothing it spells runs
                    }
                }
            }
        } catch (java.util.zip.ZipException unreadable) {
            // the adapters report an archive they cannot read
        }
        return out;
    }

    /** The wanted texts the class's string constants (constant pool tag 8) point at. */
    private static void pool(java.io.DataInputStream in, Set<String> wanted, Set<String> out) throws IOException {
        if (in.readInt() != 0xCAFEBABE) {
            return;
        }
        in.readInt();
        int count = in.readUnsignedShort();
        Map<Integer, String> texts = new HashMap<>();
        List<Integer> strings = new ArrayList<>();
        for (int i = 1; i < count; i++) {
            int tag = in.readUnsignedByte();
            if (tag == 1) {
                String text = in.readUTF();
                if (wanted.contains(text)) {
                    texts.put(i, text);
                }
            } else if (tag == 8) {
                strings.add(in.readUnsignedShort());
            } else if (tag == 5 || tag == 6) {
                in.readLong();
                i++;
            } else {
                in.skipBytes(tag == 7 || tag == 16 || tag == 19 || tag == 20 ? 2 : tag == 15 ? 3 : 4);
            }
        }
        for (int index : strings) {
            String text = texts.get(index);
            if (text != null) {
                out.add(text);
            }
        }
    }
}
