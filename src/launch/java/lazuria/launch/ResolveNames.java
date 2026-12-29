package lazuria.launch;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * A readable name per archive for the plan's JSON (docs/resolver/README.md, "Schema"): a jar-mod's comment line
 * above it in {@code jarmods.list} (MultiMC names jar-mods by UUID and writes the component's name there), a Fabric
 * mod's {@code name}, an archive's {@code mod_} class, else its file name.
 */
final class ResolveNames {
    private static final Pattern NAME = Pattern.compile("\"name\"\\s*:\\s*\"([^\"]+)\"");

    private ResolveNames() {
    }

    static Map<String, String> of(Path gameDir, Map<String, List<String>> ecosystems) throws IOException {
        Map<String, String> out = new TreeMap<>();
        Path list = gameDir.resolve(JarMods.LIST);
        if (Files.isRegularFile(list)) {
            String comment = null;
            for (String line : lazuria.launch.inputs.SettingsText.lines(list)) {
                String entry = line.trim();
                if (entry.startsWith("#")) {
                    comment = entry.substring(1).trim();
                } else if (!entry.isEmpty()) {
                    entry = JarMods.path(entry);
                    out.put(entry, comment != null && !comment.isEmpty() ? comment : file(entry));
                    comment = null;
                }
            }
        }
        ecosystems.values().forEach(archives -> archives.stream().filter(a -> !out.containsKey(a)).forEach(a -> {
            out.put(a, archive(gameDir.resolve(a), a));
        }));
        out.keySet().retainAll(new java.util.HashSet<>(ecosystems.values().stream()
                .flatMap(List::stream).collect(java.util.stream.Collectors.toList())));
        return out;
    }

    private static String archive(Path path, String archive) {
        try (ZipFile zip = new ZipFile(path.toFile())) {
            ZipEntry fabric = zip.getEntry("fabric.mod.json");
            if (fabric != null) {
                Matcher m = NAME.matcher(new String(Resolve.text(zip, fabric).getBytes(StandardCharsets.ISO_8859_1),
                        StandardCharsets.UTF_8));
                if (m.find()) {
                    return m.group(1);
                }
            }
            for (ZipEntry entry : java.util.Collections.list(zip.entries())) {
                String simple = entry.getName().substring(entry.getName().lastIndexOf('/') + 1);
                if (simple.startsWith("mod_") && simple.endsWith(".class") && simple.indexOf('$') < 0) {
                    return simple.substring(4, simple.length() - 6);
                }
            }
        } catch (IOException unreadable) {
            // the adapters report an archive they cannot read
        }
        return file(archive);
    }

    private static String file(String archive) {
        return archive.substring(archive.lastIndexOf('/') + 1).replaceFirst("\\.(jar|zip)$", "");
    }
}
