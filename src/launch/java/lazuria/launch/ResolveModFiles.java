package lazuria.launch;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * What one archive says about the mod it is, for the same-mod rule ({@link ResolveMods}): its {@code mod_}
 * classes (a ModLoader mod's, Beta's at the archive's root, 1.2.5's in any package), its {@code fabric.mod.json}
 * id, name and required mods, and its classes with the classes each extends or implements.
 */
final class ResolveModFiles {
    /** The archive, relative to the game folder. */
    final String archive;
    final String ecosystem;
    /** Whether it goes into the game itself ({@link JarMods}). */
    boolean jarMod;
    /** {@code mod_} class simple names. */
    final TreeSet<String> modClasses = new TreeSet<>();
    String fabricId;
    String fabricName;
    String fabricVersion;
    private final TreeSet<String> provides = new TreeSet<>();
    private String minecraft;
    private String environment;
    final TreeSet<String> depends = new TreeSet<>();
    /** Class name (slashed) to the classes it extends and implements; filled by {@link #readSupers}. */
    final Map<String, List<String>> supers = new LinkedHashMap<>();
    /** The classes the archive's ecosystem starts it from: its mod classes, its Fabric entrypoints. */
    final TreeSet<String> entryClasses = new TreeSet<>();
    /** Its references into the classes only blocked archives define, by those classes ({@link ResolveRefs}). */
    final Map<java.util.Set<String>, ResolveRefs.Found> references = new java.util.HashMap<>();
    /** Every class name the archive holds. */
    final TreeSet<String> classes = new TreeSet<>();

    private ResolveModFiles(String archive, String ecosystem) {
        this.archive = archive;
        this.ecosystem = ecosystem;
    }

    /**
     * An archive of {@code mods/} with its ecosystem, or null for one no ecosystem runs (the loader's own): a
     * {@code fabric.mod.json} is StationAPI's or Fabric's; a {@code mod_} class (not an inner one) with the 1.2.5
     * shape ({@code getVersion}), in any package, is 1.2.5's; one at the root otherwise is Beta's ModLoader's.
     */
    static ResolveModFiles mods(Path gameDir, String archive) throws IOException {
        String ecosystem = kind(gameDir.resolve(archive));
        return ecosystem == null ? null : read(gameDir, archive, ecosystem);
    }

    /** The ecosystem an archive in {@code mods/} belongs to; null when no adapter would claim it. */
    static String kind(Path path) throws IOException {
        try (ZipFile zip = new ZipFile(path.toFile())) {
            ZipEntry fabric = zip.getEntry("fabric.mod.json");
            if (fabric != null) {
                if (zip.getEntry("META-INF/services/lazuria.api.Adapter") != null) {
                    return null;
                }
                return Resolve.text(zip, fabric).contains("\"stationapi\"") ? "stationapi" : "fabric";
            }
            String found = null;
            for (Enumeration<? extends ZipEntry> e = zip.entries(); e.hasMoreElements();) {
                ZipEntry entry = e.nextElement();
                String name = entry.getName();
                String simple = name.substring(name.lastIndexOf('/') + 1);
                if (simple.startsWith("mod_") && simple.indexOf('$') < 0 && name.endsWith(".class") && !name.startsWith("META-INF/")) {
                    // the 1.2.5 BaseMod shape declares getVersion(), in any package as Forge 1.2.5 finds a mod class
                    // (Forestry's); Beta's declares Version(), at the archive's root
                    if (ClassNames.era125(zip, entry)) {
                        return "bridge-1.2.5";
                    }
                    found = name.indexOf('/') < 0 ? "classic" : found;
                }
            }
            return found;
        } catch (java.util.zip.ZipException unreadable) {
            return null;
        }
    }

    static ResolveModFiles read(Path gameDir, String archive, String ecosystem) throws IOException {
        ResolveModFiles out = new ResolveModFiles(archive, ecosystem);
        try (ZipFile zip = new ZipFile(gameDir.resolve(archive).toFile())) {
            for (Enumeration<? extends ZipEntry> e = zip.entries(); e.hasMoreElements();) {
                String name = e.nextElement().getName();
                if (!name.endsWith(".class") || name.startsWith("META-INF/")) {
                    continue;
                }
                String type = name.substring(0, name.length() - 6);
                out.classes.add(type);
                String simple = type.substring(type.lastIndexOf('/') + 1);
                boolean root = type.indexOf('/') < 0 || ecosystem.equals("bridge-1.2.5");
                if (root && simple.startsWith("mod_") && simple.indexOf('$') < 0) {
                    out.modClasses.add(simple);
                    out.entryClasses.add(type);
                }
            }
            ZipEntry fabric = zip.getEntry("fabric.mod.json");
            if (fabric != null) {
                out.fabric(new String(Resolve.text(zip, fabric).getBytes(StandardCharsets.ISO_8859_1),
                        StandardCharsets.UTF_8));
            }
        } catch (java.util.zip.ZipException unreadable) {
            // the adapters report an archive they cannot read
        }
        return out;
    }

    /** A host runs the client API. A Beta server supplies its own ModLoader classes. */
    static void requirements(Path game, Resolve plan, boolean server) throws IOException {
        if (!plan.refusals.isEmpty()) {
            return; // a choice can take the mod or its dependency out of the launch
        }
        if (!server && !plan.classOwners.containsKey("ModLoader")) {
            for (String path : plan.ecosystems.getOrDefault("classic", new ArrayList<>())) {
                if (!plan.blocked.containsKey(path) && needsLoader(game.resolve(path))) {
                    plan.refusals.add(new String[] {"mods.missing", path,
                            "Install ModLoader for Beta 1.7.3 as a jar-mod. Include it in jarmods.list if you use one."});
                    break;
                }
            }
        }
        List<ResolveModFiles> active = new ArrayList<>();
        TreeSet<String> present = new TreeSet<>();
        for (String family : new String[] {"stationapi", "fabric"}) {
            for (String path : plan.ecosystems.getOrDefault(family, new ArrayList<>())) {
                if (plan.blocked.containsKey(path)) {
                    continue;
                }
                ResolveModFiles file = read(game, path, family);
                if (file.fabricId == null || (server ? "client" : "server").equals(file.environment)) {
                    continue;
                }
                active.add(file);
                present.add(file.fabricId);
                present.addAll(file.provides);
            }
        }
        for (ResolveModFiles file : active) {
            if (file.minecraft != null && file.minecraft.matches("=?1\\.\\d+(\\.\\d+)?")) {
                plan.refusals.add(new String[] {"mods.version", file.archive, "It requires Minecraft "
                        + file.minecraft + ". Install the Fabric build for Beta 1.7.3 instead."});
            }
            // Fabric can satisfy a requirement with a nested module or an extra mod on its class path.
            file.depends.removeAll(present);
            if (!file.depends.isEmpty()) {
                plan.warnings.add(file.archive + " requires " + String.join(", ", file.depends)
                        + ". Install the Beta 1.7.3 builds of any of these that are not bundled.");
            }
        }
    }

    private static boolean needsLoader(Path path) throws IOException {
        try (ZipFile zip = new ZipFile(path.toFile())) {
            for (ZipEntry entry : java.util.Collections.list(zip.entries())) {
                String name = entry.getName();
                if (name.startsWith("mod_") && name.endsWith(".class") && name.indexOf('/') < 0 && name.indexOf('$') < 0) {
                    try (DataInputStream data = new DataInputStream(zip.getInputStream(entry))) {
                        List<String> parents = supers(data);
                        if (parents.contains("BaseMod") || parents.contains("BaseModMp")) {
                            return true;
                        }
                    } catch (java.io.EOFException invalid) {
                        // Only a definite dependency can stop an explicitly listed overlay.
                    }
                }
            }
        } catch (java.util.zip.ZipException unreadable) {
            // The core's streaming reader handles legacy archives.
        }
        return false;
    }

    /** Fills {@link #supers} for each class of the archive, once. */
    void readSupers(Path gameDir) throws IOException {
        if (!supers.isEmpty() || classes.isEmpty()) {
            return;
        }
        try (ZipFile zip = new ZipFile(gameDir.resolve(archive).toFile())) {
            for (String type : classes) {
                ZipEntry entry = zip.getEntry(type + ".class");
                if (entry != null) {
                    try (InputStream in = zip.getInputStream(entry)) {
                        supers.put(type, supers(new DataInputStream(in)));
                    } catch (java.io.EOFException cut) {
                        supers.put(type, new ArrayList<>()); // no class file: the game could not load it either
                    }
                }
            }
        }
    }

    /** The super class and interfaces a class file names, read from its header. */
    static List<String> supers(DataInputStream in) throws IOException {
        List<String> out = new ArrayList<>();
        if (in.readInt() != 0xCAFEBABE) {
            return out;
        }
        in.readInt();
        int count = in.readUnsignedShort();
        String[] utf8 = new String[count];
        int[] classIndex = new int[count];
        for (int i = 1; i < count; i++) {
            int tag = in.readUnsignedByte();
            if (tag == 1) {
                utf8[i] = in.readUTF();
            } else if (tag == 7) {
                classIndex[i] = in.readUnsignedShort();
            } else if (tag == 5 || tag == 6) {
                in.readLong();
                i++;
            } else {
                in.skipBytes(tag == 15 ? 3 : tag == 8 || tag == 16 || tag == 19 || tag == 20 ? 2 : 4);
            }
        }
        in.readUnsignedShort();
        in.readUnsignedShort();
        int parent = in.readUnsignedShort();
        if (parent != 0) {
            out.add(utf8[classIndex[parent]]);
        }
        int interfaces = in.readUnsignedShort();
        for (int i = 0; i < interfaces; i++) {
            out.add(utf8[classIndex[in.readUnsignedShort()]]);
        }
        return out;
    }

    /** The top-level {@code id}, {@code name} and the keys of {@code depends} of a {@code fabric.mod.json}. */
    private void fabric(String json) {
        int depth = 0;
        String key = null;
        String dependency = null;
        for (int i = 0; i < json.length(); i++) {
            char c = json.charAt(i);
            if (c == '"') {
                int end = stringEnd(json, i);
                String text = json.substring(i + 1, end);
                boolean isKey = json.substring(end + 1).trim().startsWith(":");
                if (isKey && depth == 1) {
                    key = text;
                } else if (isKey && depth == 2 && "depends".equals(key)) {
                    dependency = text;
                    depends.add(text);
                } else if (!isKey && depth == 2 && "depends".equals(key) && "minecraft".equals(dependency)) {
                    minecraft = text;
                } else if (!isKey && depth == 2 && "provides".equals(key)) {
                    provides.add(text);
                } else if (!isKey && depth == 1 && "environment".equals(key)) {
                    environment = text;
                } else if (!isKey && depth == 1 && "id".equals(key) && fabricId == null) {
                    fabricId = text;
                } else if (!isKey && depth == 1 && "name".equals(key) && fabricName == null) {
                    fabricName = text;
                } else if (!isKey && depth == 1 && "version".equals(key) && fabricVersion == null) {
                    fabricVersion = text;
                } else if (!isKey && depth > 1 && "entrypoints".equals(key) && text.indexOf('.') > 0) {
                    entryClasses.add(text.replaceAll("::.*$", "").replace('.', '/'));
                }
                i = end;
            } else if (c == '{' || c == '[') {
                depth++;
            } else if (c == '}' || c == ']') {
                depth--;
            }
        }
        depends.removeIf(id -> !mod(id));
    }

    /** The platform's own ids are no mod another ecosystem could have. */
    private static boolean mod(String id) {
        return !(id.equals("minecraft") || id.equals("java") || id.equals("fabricloader") || id.startsWith("fabric"));
    }

    private static int stringEnd(String json, int start) {
        int i = start + 1;
        while (i < json.length() && json.charAt(i) != '"') {
            i += json.charAt(i) == '\\' ? 2 : 1;
        }
        return Math.min(i, json.length() - 1);
    }

    /** Every entry name of an archive; none for one that is no zip (the jar-mod adapter reports it). */
    static List<String> entries(Path archive) throws IOException {
        List<String> names = new ArrayList<>();
        try (ZipFile zip = new ZipFile(archive.toFile())) {
            for (Enumeration<? extends ZipEntry> e = zip.entries(); e.hasMoreElements();) {
                names.add(e.nextElement().getName());
            }
        } catch (java.util.zip.ZipException unreadable) {
            // the jar-mod adapter reports an archive it cannot read
        }
        return names;
    }
}
