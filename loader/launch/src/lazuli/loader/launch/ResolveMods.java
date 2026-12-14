package lazuli.loader.launch;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * The same mod in two ecosystems runs once (loader/docs/RESOLVER.md, "The same mod"): a mod is known across
 * ecosystems by its {@code mod_} class, its {@code fabric.mod.json} id or name, or a curated rename in
 * {@link #ALIASES}; each match names its evidence. The copy of the first ecosystem in {@link #ORDER} the mod has
 * is kept, unless {@code [mods.prefer]} in {@code lazuria.toml} names another; the other copies are not loaded,
 * and so is each archive that only extends one of them ({@link ResolveExtenders}).
 */
public final class ResolveMods {
    static final String KIND = "mods.same-mod";
    /** The archives not loaded, as absolute paths separated by the path separator, for discovery and ModLoader. */
    public static final String BLOCKED = "lazuli.loader.resolve.blocked";
    /** The default winner's order: the copy a classic world already uses first. */
    static final List<String> ORDER = Arrays.asList("classic", "stationapi", "bridge-1.2.5");
    /** Curated renames ({@value #NAMES}): a {@code mod_} class or {@code fabric:<id>} to the one name of its mod. */
    static final Map<String, String> ALIASES = new HashMap<>();
    /** Names that are two unrelated mods across ecosystems, never matched by name alone. */
    static final List<String> DISTINCT = new ArrayList<>();
    /** The curated table, kept with the per-mod knowledge in loader/mod-patches/samemod. */
    static final String NAMES = "same-mod.txt";

    static {
        try (java.util.Scanner in = new java.util.Scanner(ResolveMods.class.getResourceAsStream(NAMES), "UTF-8")) {
            while (in.hasNextLine()) {
                String line = in.nextLine();
                String[] word = line.replaceAll("#.*$", "").trim().split("\\s+");
                if (word[0].equals("alias")) {
                    Arrays.asList(word).subList(2, word.length).forEach(key -> ALIASES.put(key, word[1]));
                } else if (word[0].equals("distinct")) {
                    DISTINCT.add(word[1]);
                }
            }
        }
    }

    /** Archive to the finding that blocks it. */
    final Map<String, String> blocked = new TreeMap<>();
    final List<String[]> findings = new ArrayList<>();
    /** One line of evidence per match. */
    final List<String> evidence = new ArrayList<>();
    final List<String[]> refusals = new ArrayList<>();
    /** The kept and the blocked copies' archives of each matched mod, for the world check. */
    final Map<String, List<ResolveModFiles>> losers = new TreeMap<>();
    final List<ResolveModFiles> files = new ArrayList<>();
    /** The archives of the copies kept, each with its mod: never blocked as another's extension. */
    final Map<String, String> kept = new TreeMap<>();

    /** Hands the archives not loaded to discovery ({@link #isBlocked}) and to Beta's ModLoader's folder scan. */
    static void carry(List<Path> archives) {
        StringBuilder value = new StringBuilder();
        for (Path archive : archives) {
            value.append(value.length() == 0 ? "" : java.io.File.pathSeparator).append(archive);
        }
        if (value.length() > 0) {
            System.setProperty(BLOCKED, value.toString());
        }
    }

    /** Whether the launch's plan does not load the archive. */
    public static boolean isBlocked(Path archive) {
        String abs = archive.toAbsolutePath().normalize().toString();
        return Arrays.asList(System.getProperty(BLOCKED, "").split(java.io.File.pathSeparator)).contains(abs);
    }

    /** The rule's outcome for the installed archives. */
    static ResolveMods find(Path gameDir, List<String> jarMods, Map<String, String> prefer) throws IOException {
        ResolveMods out = new ResolveMods();
        for (String archive : jarMods) {
            out.files.add(ResolveModFiles.read(gameDir, archive, "classic"));
        }
        Path folder = gameDir.resolve("mods");
        if (java.nio.file.Files.isDirectory(folder)) {
            try (java.nio.file.DirectoryStream<Path> stream = java.nio.file.Files.newDirectoryStream(folder, "*.{jar,zip}")) {
                for (Path path : stream) {
                    ResolveModFiles file = ResolveModFiles.mods(gameDir, "mods/" + path.getFileName());
                    if (file != null) {
                        out.files.add(file);
                    }
                }
            }
        }
        Map<String, List<ResolveModFiles>> groups = out.group();
        for (Map.Entry<String, List<ResolveModFiles>> g : groups.entrySet()) {
            out.keepOneCopy(g.getKey(), g.getValue(), prefer);
        }
        ResolveExtenders.blockExtenders(gameDir, out);
        return out;
    }

    /** The loader family of an ecosystem: Fabric runs StationAPI's mods and plain Fabric mods alike. */
    static String family(String ecosystem) {
        return ecosystem.equals("fabric") ? "stationapi" : ecosystem;
    }

    /** The mods with copies in several families, by mod name; the archives with no copy elsewhere left out. */
    private Map<String, List<ResolveModFiles>> group() {
        Map<String, String> parent = new HashMap<>();
        Map<ResolveModFiles, List<String>> names = new HashMap<>();
        for (ResolveModFiles file : files) {
            List<String> own = names(file);
            names.put(file, own);
            for (String name : own) {
                parent.putIfAbsent(name, name);
                union(parent, own.get(0), name);
            }
        }
        Map<String, List<ResolveModFiles>> byRoot = new TreeMap<>();
        for (ResolveModFiles file : files) {
            if (!names.get(file).isEmpty()) {
                byRoot.computeIfAbsent(find(parent, names.get(file).get(0)), k -> new ArrayList<>()).add(file);
            }
        }
        Map<String, List<ResolveModFiles>> out = new TreeMap<>();
        for (List<ResolveModFiles> group : byRoot.values()) {
            TreeSet<String> families = new TreeSet<>();
            group.forEach(f -> families.add(family(f.ecosystem)));
            if (families.size() > 1) {
                out.put(modName(group, names), group);
            }
        }
        return out;
    }

    /** An archive's names: each of its keys' alias, else the key without {@code mod_}, lower case, letters only. */
    private static List<String> names(ResolveModFiles file) {
        List<String> out = new ArrayList<>();
        for (String type : file.modClasses) {
            out.add(ALIASES.getOrDefault(type, plain(type.substring(4), file)));
        }
        if (file.fabricId != null) {
            out.add(ALIASES.getOrDefault("fabric:" + file.fabricId, plain(file.fabricId, file)));
            if (file.fabricName != null && !ALIASES.containsKey("fabric:" + file.fabricId)) {
                out.add(plain(file.fabricName, file));
            }
        }
        return out;
    }

    private static String plain(String key, ResolveModFiles file) {
        String name = key.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
        return DISTINCT.contains(name) ? name + "@" + family(file.ecosystem) : name;
    }

    /** The group's name: a curated one when it has one, else its classic copy's, else the first in order. */
    private static String modName(List<ResolveModFiles> group, Map<ResolveModFiles, List<String>> names) {
        TreeSet<String> all = new TreeSet<>();
        for (ResolveModFiles file : group) {
            for (String name : names.get(file)) {
                if (ALIASES.containsValue(name)) {
                    return name;
                }
                all.add(file.ecosystem.equals("classic") ? " " + name : name);
            }
        }
        return all.first().trim();
    }

    private static String find(Map<String, String> parent, String name) {
        String root = name;
        while (!parent.get(root).equals(root)) {
            root = parent.get(root);
        }
        return root;
    }

    private static void union(Map<String, String> parent, String a, String b) {
        String ra = find(parent, a);
        String rb = find(parent, b);
        if (!ra.equals(rb)) {
            parent.put(ra.compareTo(rb) < 0 ? rb : ra, ra.compareTo(rb) < 0 ? ra : rb);
        }
    }

    /** Keeps one family's copy of the mod and blocks the others, naming the evidence. */
    private void keepOneCopy(String mod, List<ResolveModFiles> group, Map<String, String> prefer) {
        TreeSet<String> families = new TreeSet<>();
        StringBuilder proof = new StringBuilder();
        for (ResolveModFiles file : group) {
            families.add(family(file.ecosystem));
            proof.append(proof.length() == 0 ? "" : "; ").append(file.archive).append(" (").append(file.ecosystem)
                    .append(", ").append(evidence(file)).append(')');
        }
        String winner = winner(mod, families, prefer);
        if (winner == null) {
            return;
        }
        evidence.add(mod + ": " + proof);
        List<String> kept = new ArrayList<>();
        List<String> lost = new ArrayList<>();
        for (ResolveModFiles file : group) {
            boolean keep = family(file.ecosystem).equals(winner);
            (keep ? kept : lost).add(file.archive);
            if (keep) {
                this.kept.put(file.archive, mod);
            }
            if (!keep) {
                blocked.put(file.archive, mod);
                losers.computeIfAbsent(mod, k -> new ArrayList<>()).add(file);
            }
        }
        families.remove(winner);
        findings.add(new String[] {KIND, mod, winner + " " + String.join(" ", families),
                "one mod in " + winner + " and " + String.join(" and ", families) + ": the " + winner + " copy runs",
                "kept " + String.join(" ", kept) + "; not loaded: " + String.join(" ", lost)});
    }

    /** The player's choice for the mod, else the first family in {@link #ORDER}; null when the choice is refused. */
    private String winner(String mod, TreeSet<String> families, Map<String, String> prefer) {
        String chosen = prefer.get(mod);
        if (chosen == null) {
            return ORDER.stream().filter(families::contains).findFirst().orElse(families.first());
        }
        String family = family(chosen.equals("1.2.5") ? "bridge-1.2.5" : chosen);
        if (!families.contains(family)) {
            refusals.add(new String[] {"mods.prefer", mod, "[mods.prefer] names " + chosen + ", which has no copy of "
                    + mod + "; its copies are in " + String.join(" ", families)});
            return null;
        }
        return family;
    }

    private static String evidence(ResolveModFiles file) {
        List<String> out = new ArrayList<>();
        file.modClasses.forEach(c -> out.add("mod class " + c));
        if (file.fabricId != null) {
            out.add("fabric id " + file.fabricId + (file.fabricName == null ? "" : ", name " + file.fabricName));
        }
        return String.join(", ", out);
    }
}
