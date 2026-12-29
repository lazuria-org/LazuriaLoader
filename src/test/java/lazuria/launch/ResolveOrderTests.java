package lazuria.launch;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** The resolver reads mods/ by file name, so a host and a guest whose folders list it in other orders agree. */
public final class ResolveOrderTests {
    private ResolveOrderTests() {
    }

    /** Archives written out of name order (and listed in that order or its reverse) are still read in name order. */
    public static void testModsAreReadByNameNotByListing() throws Exception {
        Path game = Files.createTempDirectory("resolve-order");
        Files.createDirectories(game.resolve("mods"));
        for (String name : new String[] {"mid.zip", "zeta.zip", "alpha.zip", "beta.zip"}) {
            archive(game.resolve("mods/" + name), "mod_" + name.substring(0, name.indexOf('.')) + ".class");
        }
        List<String> read = new ArrayList<>();
        for (ResolveModFiles file : ResolveMods.find(game, new ArrayList<>(), ResolvePrefs.read(game)).files) {
            read.add(file.archive);
        }
        List<String> sorted = new ArrayList<>(read);
        sorted.sort(null);
        if (read.size() != 4 || !read.equals(sorted)) {
            throw new AssertionError("mods/ read in listing order: " + read);
        }
    }

    private static void archive(Path path, String... entries) throws IOException {
        try (OutputStream out = Files.newOutputStream(path); ZipOutputStream zip = new ZipOutputStream(out)) {
            for (String entry : entries) {
                zip.putNextEntry(new ZipEntry(entry));
                zip.write(ModEntryTests.entry(entry.replace(".class", ""), false));
                zip.closeEntry();
            }
        }
    }
}
