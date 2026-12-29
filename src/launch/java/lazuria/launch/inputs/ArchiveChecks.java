package lazuria.launch.inputs;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;
import lazuria.launch.JarMods;

/** Files the player can repair before we try to order jar-mods or start Fabric. */
public final class ArchiveChecks {
    private final List<String[]> refused;
    private final Map<Long, List<Path>> sizes = new HashMap<>();

    private ArchiveChecks(List<String[]> refused) {
        this.refused = refused;
    }

    public static void check(Path game, List<String[]> refused) throws IOException {
        ArchiveChecks checks = new ArchiveChecks(refused);
        Set<Path> listed = new HashSet<>();
        if (Files.isRegularFile(game.resolve(JarMods.LIST))) {
            for (String entry : JarMods.of(game)) {
                Path file;
                try {
                    file = game.resolve(entry).normalize();
                } catch (java.nio.file.InvalidPathException invalid) {
                    checks.stop("list", entry, "Correct this path in jarmods.list.");
                    continue;
                }
                if (!listed.add(file)) {
                    checks.stop("list", entry, "This file occurs twice in jarmods.list. Keep one line for it.");
                } else if (!Files.isRegularFile(file)) {
                    checks.stop("list", entry, "Restore this file or correct its path in jarmods.list.");
                } else {
                    checks.inspect(file, entry, true);
                }
            }
        }
        Path folder = game.resolve("mods");
        if (!Files.isDirectory(folder)) {
            return;
        }
        List<Path> files = new ArrayList<>();
        try (DirectoryStream<Path> paths = Files.newDirectoryStream(folder)) {
            for (Path path : paths) {
                if (Files.isRegularFile(path) && !listed.contains(path.normalize()) && archive(path.toString())) {
                    files.add(path);
                }
            }
        }
        Collections.sort(files);
        for (Path file : files) {
            checks.inspect(file, "mods/" + file.getFileName(), false);
        }
    }

    private void inspect(Path file, String label, boolean listed) {
        try (ZipFile zip = new ZipFile(file.toFile())) {
            boolean fabric = zip.getEntry("fabric.mod.json") != null;
            boolean code = false;
            boolean mod = false;
            boolean assets = false;
            String inner = null;
            Set<String> names = new HashSet<>();
            for (Enumeration<? extends ZipEntry> entries = zip.entries(); entries.hasMoreElements();) {
                ZipEntry entry = entries.nextElement();
                String name = entry.getName();
                if (entry.isDirectory()) {
                    continue;
                }
                if (!names.add(name)) {
                    stop("broken", label, "It has two entries named " + name + ". Replace the archive.");
                    return;
                }
                if (name.startsWith("META-INF/")) {
                    continue;
                }
                if (archive(name)) {
                    inner = name;
                } else if (name.endsWith(".class")) {
                    code = true;
                    mod |= name.substring(name.lastIndexOf('/') + 1).startsWith("mod_");
                } else if (!name.toLowerCase(java.util.Locale.ROOT).matches(".*\\.(txt|md|html?)")) {
                    assets = true;
                }
            }
            if (fabric) {
                return; // Fabric's own nested modules stay inside their outer archive
            }
            if (zip.getEntry("META-INF/mods.toml") != null || zip.getEntry("META-INF/neoforge.mods.toml") != null
                    || zip.getEntry("quilt.mod.json") != null) {
                stop("version", label, "This mod targets another loader. Use a Beta 1.7.3 build or a supported 1.2.5 client mod.");
            } else if (!code && inner != null) {
                stop("wrapped", label, "This download contains " + inner + ". Put the mod archives themselves in place of the outer file.");
            } else if (!code && !assets && !listed) {
                stop("empty", label, "No mod or game resources found. Move this file out of mods and install the mod archive.");
            } else if (mod && !listed) {
                duplicate(file, label);
            }
        } catch (ZipException bad) {
            // Some old archives have a directory the JDK rejects but the core reads as a stream.
            if (!streamed(file)) {
                broken(label);
            }
        } catch (IOException | IllegalArgumentException bad) {
            broken(label);
        }
    }

    private void duplicate(Path file, String label) throws IOException {
        List<Path> others = sizes.computeIfAbsent(Files.size(file), key -> new ArrayList<>());
        for (Path other : others) {
            if (same(file, other)) {
                stop("duplicate", label, "This is another copy of mods/" + other.getFileName() + ". Keep just one file.");
                return;
            }
        }
        others.add(file);
    }

    private static boolean same(Path a, Path b) throws IOException {
        try (InputStream first = new java.io.BufferedInputStream(Files.newInputStream(a));
                InputStream second = new java.io.BufferedInputStream(Files.newInputStream(b))) {
            for (int n = first.read(); n >= 0; n = first.read()) {
                if (n != second.read()) {
                    return false;
                }
            }
            return second.read() < 0;
        }
    }

    private static boolean streamed(Path file) {
        try (ZipInputStream in = new ZipInputStream(Files.newInputStream(file))) {
            boolean read = false;
            for (ZipEntry entry = in.getNextEntry(); entry != null; entry = in.getNextEntry()) {
                read |= !entry.isDirectory();
                in.closeEntry();
            }
            return read;
        } catch (IOException | IllegalArgumentException bad) {
            return false;
        }
    }

    private static boolean archive(String path) {
        return path.endsWith(".jar") || path.endsWith(".zip");
    }

    private void broken(String label) {
        stop("broken", label, "Cannot read this archive. Replace it with a complete JAR or ZIP.");
    }

    private void stop(String code, String label, String reason) {
        refused.add(new String[] {"mods." + code, label, reason});
    }
}
