package lazuria.launch;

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
 * The same mod in two ecosystems runs once (docs/resolver/same-mod.md, "The same mod"): a mod is known across
 * ecosystems by its {@code mod_} class, its {@code fabric.mod.json} id or name, or a curated rename in
 * {@link #ALIASES}; each match names its evidence. No copy wins by default:
 * {@link ResolveSettle} keeps the one {@code [mods.prefer]}, the saved worlds or a joining client's host settles,
 * else the launch is refused ({@link ResolveChoices}); the other copies are not loaded, and so is each archive that
 * only extends one of them ({@link ResolveExtenders}).
 */
public final class ResolveMods {
    static final String KIND = "mods.same-mod";
    /** The archives not loaded, as absolute paths separated by the path separator, for discovery and ModLoader. */
    public static final String BLOCKED = "lazuria.resolve.blocked";
    /** Curated renames ({@value #NAMES}): a {@code mod_} class or {@code fabric:<id>} to the one name of its mod. */
    static final Map<String, String> ALIASES = new HashMap<>();
    /** Names that are two unrelated mods across ecosystems, never matched by name alone. */
    static final List<String> DISTINCT = new ArrayList<>();
    /** The curated table, kept with the per-mod knowledge in src/mods/patches/samemod. */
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
    final List<ResolveModFiles> files = new ArrayList<>();
    /** The archives of the copies kept, each with its mod: never blocked as another's extension. */
    final Map<String, String> kept = new TreeMap<>();
    /** How each settled mod was settled: its copy, by whom, the evidence ({@link ResolveSettle}). */
    final Map<String, ResolveSettle.Settled> settled = new TreeMap<>();
    /** More fields of a refusal's JSON row, by {@code <code> <subject>}: its fixes and choices. */
    final Map<String, Map<String, Object>> extra = new TreeMap<>();
    /** More fields of a conflict's JSON row, by {@code <kind> <subject>}: what blocks it, how it was settled. */
    final Map<String, Map<String, Object>> conflictExtra = new TreeMap<>();
    /** Where each copy keeps its files ({@link ResolveFolders}), by mod. */
    Map<String, List<ResolveFolders.Copy>> folders = new TreeMap<>();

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
    static ResolveMods find(Path gameDir, List<String> jarMods, ResolvePrefs prefs) throws IOException {
        ResolveMods out = new ResolveMods();
        ResolveHeld.forget();
        for (String archive : jarMods) {
            ResolveModFiles file = ResolveModFiles.read(gameDir, archive, "classic");
            file.jarMod = true;
            out.files.add(file);
        }
        Path folder = gameDir.resolve("mods");
        if (java.nio.file.Files.isDirectory(folder)) {
            // by name, not the folder's listing order: host and guest must reach the same plan (and fingerprint)
            // whatever order their file systems list mods/ in
            List<Path> archives = new ArrayList<>();
            try (java.nio.file.DirectoryStream<Path> stream = java.nio.file.Files.newDirectoryStream(folder, "*.{jar,zip}")) {
                stream.forEach(archives::add);
            }
            archives.sort(java.util.Comparator.comparing(p -> p.getFileName().toString()));
            for (Path path : archives) {
                String name = "mods/" + path.getFileName();
                ResolveModFiles file = jarMods.contains(name) ? null : ResolveModFiles.mods(gameDir, name);
                if (file != null) {
                    out.files.add(file);
                }
            }
        }
        Map<String, List<ResolveModFiles>> groups = out.group();
        out.folders = ResolveFolders.copyFolders(groups);
        Map<String, List<ResolveModFiles>> sameId = ResolveSameId.sameIdGroups(out.files);
        Map<String, Map<String, Map<String, TreeSet<String>>>> worlds = ResolveWorlds.held(gameDir, out, groups);
        Map<String, String> host = ResolveSettle.hostPlan(gameDir);
        // what the last host said is of no use when no such copy is here: the next one is asked, and no host keeps a
        // player's game from starting again
        groups.forEach((mod, copies) -> {
            if (copies.stream().noneMatch(f -> family(f.ecosystem).equals(host.get(mod)))) {
                host.remove(mod);
            }
        });
        java.util.Set<String> all = new TreeSet<>(groups.keySet());
        all.addAll(sameId.keySet());
        if (prefs.join && all.stream().anyMatch(m -> !prefs.prefer.containsKey(m) && !host.containsKey(m))) {
            host.putAll(ResolveAsk.host(gameDir, prefs.joinTls(gameDir))); // a joining client asks its host before any game class loads
        }
        Map<String, List<ResolveModFiles>> unsettled = new TreeMap<>();
        for (Map.Entry<String, List<ResolveModFiles>> g : groups.entrySet()) {
            String mod = g.getKey();
            TreeSet<String> families = new TreeSet<>();
            g.getValue().forEach(f -> families.add(family(f.ecosystem)));
            Map<String, Map<String, TreeSet<String>>> held = new TreeMap<>();
            worlds.forEach((world, mods) -> {
                if (mods.containsKey(mod)) {
                    held.put(world, mods.get(mod));
                }
            });
            int refused = out.refusals.size();
            List<String> archives = new ArrayList<>();
            g.getValue().forEach(f -> archives.add(f.archive));
            ResolveSettle.Settled settled = ResolveSettle.settleCopy(mod, families, held, prefs, host, out.refusals, out.extra);
            for (String[] r : out.refusals.subList(refused, out.refusals.size())) {
                out.extra.computeIfAbsent(r[0] + " " + r[1], k -> Resolve.object()).put("claims", String.join(" ", archives));
            }
            out.keepOneCopy(mod, g.getValue(), settled);
            if (settled == null && refused == out.refusals.size()) {
                unsettled.put(mod, g.getValue());
            }
        }
        ResolveExtenders.blockExtenders(gameDir, out);
        List<String> copies = new ArrayList<>();
        groups.values().forEach(g -> g.forEach(f -> copies.add(f.archive)));
        ResolveDependents.refuseHeldDependents(gameDir, out, copies);
        OldWorld.noteOff(gameDir, out, groups);
        for (Map.Entry<String, List<ResolveModFiles>> g : unsettled.entrySet()) {
            ResolveChoices.refuseUnsettled(gameDir, out, g.getKey(), g.getValue());
        }
        ResolveSameId.settleSameId(out, sameId, prefs, host);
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
    static List<String> names(ResolveModFiles file) {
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

    /** Keeps the settled family's copy of the mod and blocks the others, naming the evidence; none when unsettled. */
    private void keepOneCopy(String mod, List<ResolveModFiles> group, ResolveSettle.Settled settled) {
        TreeSet<String> families = new TreeSet<>();
        StringBuilder proof = new StringBuilder();
        for (ResolveModFiles file : group) {
            families.add(family(file.ecosystem));
            proof.append(proof.length() == 0 ? "" : "; ").append(file.archive).append(" (").append(file.ecosystem)
                    .append(", ").append(evidence(file)).append(')');
        }
        evidence.add(mod + ": " + proof);
        if (settled == null) {
            return;
        }
        this.settled.put(mod, settled);
        String winner = settled.family;
        List<String> kept = new ArrayList<>();
        List<String> lost = new ArrayList<>();
        for (ResolveModFiles file : group) {
            boolean keep = family(file.ecosystem).equals(winner);
            (keep ? kept : lost).add(file.archive);
            if (keep) {
                this.kept.put(file.archive, mod);
            } else {
                blocked.put(file.archive, mod);
            }
        }
        families.remove(winner);
        Map<String, Object> row = conflictExtra.computeIfAbsent(KIND + " " + mod, k -> Resolve.object());
        row.put("copy", winner);
        row.put("settled_by", settled.by);
        row.put("kept", kept);
        row.put("not_loaded", lost);
        String others = String.join(" and ", families);
        String runs = winner.isEmpty() ? "no copy runs until a host settles it" : "the " + winner + " copy runs";
        findings.add(new String[] {KIND, mod, (winner + " " + String.join(" ", families)).trim(),
                "one mod in " + (winner.isEmpty() ? others : winner + " and " + others) + ": " + runs,
                (kept.isEmpty() ? "" : "kept " + String.join(" ", kept) + "; ") + "not loaded: " + String.join(" ", lost)
                        + " (settled by " + settled.by + ")"});
    }

    static String evidence(ResolveModFiles file) {
        List<String> out = new ArrayList<>();
        file.modClasses.forEach(c -> out.add("mod class " + c));
        if (file.fabricId != null) {
            out.add("fabric id " + file.fabricId + (file.fabricName == null ? "" : ", name " + file.fabricName));
        }
        return String.join(", ", out);
    }
}
