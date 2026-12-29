package lazuria.launch;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * The jar-mods among the archives of {@code mods/}: those that carry a copy of one of the game's classes, ModLoader
 * and Forge for Beta included, a plain library no other ecosystem starts, and ModLoader mods that carry different
 * copies of one class (a mod and its patch), which need an order too. A mod of another game version names its classes
 * with the same short names, so most of an archive's copies must extend what the game's own do.
 */
final class JarModFinder {
    /** A system property naming the game's JAR when it is not on the class path (a plan made with no launch). */
    static final String GAME = "lazuria.game.jar";
    /** Each jar-mod by its name in the game folder, with its class files by class name. */
    final Map<String, Map<String, byte[]>> found = new TreeMap<>();
    /** The game's own copy of each class a jar-mod carries. */
    final Map<String, byte[]> game = new TreeMap<>();
    /** The classes of the game those extend, up to the first that is not the game's. */
    final Map<String, byte[]> above = new TreeMap<>();
    /** The ModLoader mods that change no class of the game. */
    private final Map<String, Map<String, byte[]>> plain = new TreeMap<>();

    static JarModFinder find(Path gameDir) throws IOException {
        JarModFinder out = new JarModFinder();
        File jar = gameJar();
        Path mods = gameDir.resolve("mods");
        if (JarMods.listed(gameDir) || jar == null || !Files.isDirectory(mods)) {
            return out;
        }
        List<Path> archives = new ArrayList<>();
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(mods, "*.{jar,zip}")) {
            stream.forEach(archives::add);
        }
        Collections.sort(archives);
        try (ZipFile original = new ZipFile(jar)) {
            for (Path archive : archives) {
                if (Files.isRegularFile(archive)) {
                    out.look("mods/" + archive.getFileName(), archive, original);
                }
            }
            for (byte[] file : new ArrayList<>(out.game.values())) {
                String parent = ClassNames.read(file).parent;
                ZipEntry entry = original.getEntry(parent + ".class");
                while (entry != null && !out.above.containsKey(parent)) {
                    out.above.put(parent, read(original, entry));
                    parent = ClassNames.read(out.above.get(parent)).parent;
                    entry = original.getEntry(parent + ".class");
                }
            }
        }
        out.addClashing();
        return out;
    }

    /** Moves each plain mod with another archive's class, in a different copy, to the jar-mods. */
    private void addClashing() {
        Map<String, List<String>> carriers = new TreeMap<>();
        for (Map<String, Map<String, byte[]>> group : java.util.Arrays.asList(found, plain)) {
            group.forEach((name, classes) -> classes.keySet().forEach(
                    type -> carriers.computeIfAbsent(type, k -> new ArrayList<>()).add(name)));
        }
        carriers.forEach((type, names) -> {
            byte[] first = classes(names.get(0)).get(type);
            if (names.stream().anyMatch(name -> !java.util.Arrays.equals(first, classes(name).get(type)))) {
                names.stream().filter(plain::containsKey).forEach(name -> found.put(name, plain.get(name)));
            }
        });
    }

    private Map<String, byte[]> classes(String name) {
        return found.getOrDefault(name, plain.get(name));
    }

    private void look(String name, Path archive, ZipFile original) throws IOException {
        Map<String, byte[]> classes = new TreeMap<>();
        Map<String, byte[]> replaced = new TreeMap<>();
        String kind = ResolveModFiles.kind(archive);
        int alike = 0;
        try (ZipFile zip = new ZipFile(archive.toFile())) {
            ZipEntry manifest = zip.getEntry("META-INF/MANIFEST.MF");
            if (kind != null && !kind.equals("classic") || zip.getEntry("fabric.mod.json") != null
                    || manifest != null && Resolve.text(zip, manifest).contains("JarModAgent")) {
                return;
            }
            for (Enumeration<? extends ZipEntry> e = zip.entries(); e.hasMoreElements();) {
                ZipEntry entry = e.nextElement();
                String path = entry.getName();
                if (!path.endsWith(".class") || path.startsWith("META-INF/")) {
                    continue;
                }
                byte[] file = read(zip, entry);
                classes.put(path.substring(0, path.length() - 6), file);
                ZipEntry own = original.getEntry(path);
                if (own != null) {
                    byte[] bytes = read(original, own);
                    replaced.put(path.substring(0, path.length() - 6), bytes);
                    alike += ClassNames.read(bytes).parent.equals(ClassNames.read(file).parent) ? 1 : 0;
                }
            }
        } catch (java.util.zip.ZipException unreadable) {
            return; // no adapter could read it either
        }
        boolean library = kind == null && replaced.isEmpty() && !classes.isEmpty();
        if (library || !replaced.isEmpty() && 2 * alike >= replaced.size()) {
            found.put(name, classes);
            game.putAll(replaced);
        } else if (kind != null && replaced.isEmpty()) {
            plain.put(name, classes);
        }
    }

    /** The JAR the game's main class comes from. */
    static File gameJar() {
        // An installed server keeps the game off the loader class path.
        String named = System.getProperty(GAME, System.getProperty("fabric.gameJarPath"));
        if (named != null) {
            return new File(named);
        }
        for (String main : new String[] {"net/minecraft/client/Minecraft.class", "net/minecraft/server/MinecraftServer.class"}) {
            URL url = ClassLoader.getSystemResource(main);
            if (url != null && url.getProtocol().equals("jar")) {
                try {
                    String path = url.getPath();
                    return new File(new java.net.URI(path.substring(0, path.lastIndexOf("!/"))));
                } catch (java.net.URISyntaxException | IllegalArgumentException odd) {
                    return null;
                }
            }
        }
        return null;
    }

    private static byte[] read(ZipFile zip, ZipEntry entry) throws IOException {
        try (InputStream in = zip.getInputStream(entry)) {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] part = new byte[8192];
            for (int n = in.read(part); n >= 0; n = in.read(part)) {
                out.write(part, 0, n);
            }
            return out.toByteArray();
        }
    }
}
