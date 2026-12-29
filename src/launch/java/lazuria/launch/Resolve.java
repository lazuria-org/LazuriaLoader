package lazuria.launch;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * The resolver's plan for one game folder, computed from the installed archives before any game
 * class loads (docs/resolver/README.md). It names the ecosystems present, who owns each game class
 * a jar-mod replaces, who decides each contested rule, and each conflict with its resolution or a
 * refusal. A single ecosystem keeps its files unless a duplicate has to be left out.
 */
public final class Resolve {
    /** Launch defaults for the running game, below the player's settings. */
    public static final String DEFAULT = "lazuria.resolve.default.";
    public static final String SCHEMA = "lazuria.resolve.v1";
    public static final String PLAN = "resolver-plan.json";
    public static final String REPORT = "resolver-report.txt";
    /** The plan's fingerprint (SHA-256 of the JSON), for the host to send to guests. */
    public static final String FINGERPRINT = "lazuria.resolve.fingerprint";
    /** The plan's lines host and guest must share ({@link #agreement}), for the host's first packet. */
    public static final String AGREEMENT = "lazuria.resolve.agreement";
    /** "true" when the plan has mods of any ecosystem; not a line of the agreement, which older loaders compare. */
    public static final String MODS = "lazuria.resolve.mods";
    /** The agreement line of one 1.2.5 archive, by its SHA-256: host and guest share the 1.2.5 mod set. */
    public static final String MODS_125 = "plan bridge-1.2.5 ";

    final Map<String, List<String>> ecosystems = new TreeMap<>();
    final Map<String, List<String>> classOwners = new TreeMap<>();
    final List<String[]> rules = new ArrayList<>();
    final List<String[]> conflicts = new ArrayList<>();
    final List<String[]> refusals = new ArrayList<>();
    /** The id table's entries ({@link ResolveIds}): kind, id range, owners, status. */
    final List<String[]> ids = new ArrayList<>();
    /** The numbers mods' own files claim, per kind, for the 1.2.5 bridge ({@link ResolveReserved#CLAIMED}). */
    public final Map<String, String> claimed = new java.util.TreeMap<>();
    /** The SHA-256 of each 1.2.5 archive, sorted: the 1.2.5 mod set host and guest must share. */
    final java.util.SortedSet<String> mods125 = new java.util.TreeSet<>();
    /** The archives the same-mod rule does not load, each with the mod or the finding that blocks it. */
    final Map<String, String> blocked = new TreeMap<>();
    /** A readable name per archive ({@link ResolveNames}). */
    final Map<String, String> names = new TreeMap<>();
    /** More fields of a conflict's JSON row, by {@code <kind> <subject>}. */
    final Map<String, Map<String, Object>> conflictFields = new TreeMap<>();
    /** The same-mod rule's evidence, one line per match. */
    final List<String> sameMod = new ArrayList<>();
    /** How each mod in several ecosystems was settled ({@link ResolveSettle}). */
    final Map<String, ResolveSettle.Settled> settled = new TreeMap<>();
    /** More fields of a refusal's JSON row, by {@code <code> <subject>}: its fixes and choices. */
    final Map<String, Map<String, Object>> refusalFields = new TreeMap<>();
    /** Where each copy of a mod in several ecosystems keeps its files ({@link ResolveFolders}). */
    final Map<String, List<ResolveFolders.Copy>> folders = new TreeMap<>();

    private Resolve() {
    }

    /** The plan for the game folder on the given side. */
    public static Resolve plan(Path gameDir, boolean server) throws IOException {
        Resolve plan = new Resolve();
        lazuria.launch.inputs.ArchiveChecks.check(gameDir, plan.refusals);
        if (plan.refusals.isEmpty()) {
            try {
                return discover(gameDir, server, plan);
            } catch (ClassNames.Broken bad) {
                plan.refusals.add(new String[] {"mods.broken", bad.getMessage(),
                        "Cannot read this mod class. Replace the archive with a complete copy."});
            }
        }
        return plan;
    }

    private static Resolve discover(Path gameDir, boolean server, Resolve plan) throws IOException {
        List<String> jarMods = JarModOrder.plan(gameDir, plan);
        jarMods.forEach(entry -> plan.add("classic", entry));
        Path mods = gameDir.resolve("mods");
        if (Files.isDirectory(mods)) {
            List<Path> listed = new ArrayList<>();
            try (DirectoryStream<Path> stream = Files.newDirectoryStream(mods)) {
                stream.forEach(listed::add);
            }
            listed.sort(java.util.Comparator.comparing(p -> p.getFileName().toString())); // as ResolveMods.find
            for (Path path : listed) {
                String name = path.getFileName().toString();
                String kind = !jarMods.contains("mods/" + name) && Files.isRegularFile(path) && (name.endsWith(".jar") || name.endsWith(".zip"))
                        ? kind(path) : null;
                if (kind != null) {
                    plan.add(kind, "mods/" + name);
                }
            }
        }
        if (plan.ecosystems.size() > 1 || plan.ecosystems.getOrDefault("fabric", new ArrayList<>()).size() > 1
                || plan.ecosystems.getOrDefault("stationapi", new ArrayList<>()).size() > 1) {
            plan.sameMod(gameDir, jarMods);
        }
        for (String entry : jarMods) {
            for (String name : plan.blocked.containsKey(entry) ? new ArrayList<String>() : ResolveModFiles.entries(gameDir.resolve(entry))) {
                if (name.endsWith(".class") && !name.startsWith("META-INF/")) {
                    plan.classOwners.computeIfAbsent(name.substring(0, name.length() - 6), k -> new ArrayList<>())
                            .add(entry);
                }
            }
        }
        for (String archive : plan.ecosystems.getOrDefault("bridge-1.2.5", new ArrayList<>())) {
            if (!plan.blocked.containsKey(archive)) {
                plan.mods125.add(sha256(Files.readAllBytes(gameDir.resolve(archive))));
            }
        }
        plan.decide(gameDir, server);
        plan.names.putAll(ResolveNames.of(gameDir, plan.ecosystems));
        return plan;
    }

    /** The same mod in several ecosystems runs once ({@link ResolveMods}); a world's saved copy is kept. */
    private void sameMod(Path gameDir, List<String> jarMods) throws IOException {
        ResolveMods mods = ResolveMods.find(gameDir, jarMods, ResolvePrefs.read(gameDir));
        blocked.putAll(mods.blocked);
        conflicts.addAll(mods.findings);
        refusals.addAll(mods.refusals);
        sameMod.addAll(mods.evidence);
        settled.putAll(mods.settled);
        refusalFields.putAll(mods.extra);
        conflictFields.putAll(mods.conflictExtra);
        folders.putAll(mods.folders);
        // the log's lines; stderr keeps a dry run's JSON on stdout whole
        mods.evidence.forEach(line -> System.err.println("[lazuria-loader] " + ResolveMods.KIND + " " + line));
        settled.forEach((mod, s) -> System.err.println("[lazuria-loader] " + ResolveMods.KIND + " " + mod + ": "
                + ResolveLines.settledOf(s)));
    }

    /** The copy of each mod in several ecosystems this plan runs, by family: what the launch records. */
    public Map<String, String> copies() {
        Map<String, String> out = new TreeMap<>();
        settled.forEach((mod, s) -> {
            if (!s.family.isEmpty()) {
                out.put(mod, s.family);
            }
        });
        return out;
    }

    /** The archives the same-mod rule does not load, as absolute paths ({@link ResolveMods#BLOCKED}). */
    public List<Path> blocked(Path gameDir) {
        List<Path> out = new ArrayList<>();
        blocked.keySet().forEach(archive -> out.add(gameDir.resolve(archive).toAbsolutePath().normalize()));
        return out;
    }

    /** Whether the plan changes nothing: at most one ecosystem and no copy left out. */
    public boolean identity() {
        return ecosystems.size() <= 1 && blocked.isEmpty();
    }

    private void add(String ecosystem, String archive) {
        List<String> archives = ecosystems.computeIfAbsent(ecosystem, k -> new ArrayList<>());
        archives.add(archive);
        java.util.Collections.sort(archives);
    }

    private void decide(Path gameDir, boolean server) throws IOException {
        ids.addAll(ResolveIds.plan(ecosystems.keySet()));
        boolean station = ecosystems.containsKey("stationapi");
        boolean era125 = station && ecosystems.containsKey("bridge-1.2.5");
        if (!identity() && ecosystems.containsKey("classic")) {
            boolean idResolver = classOwners.containsKey("IDResolver");
            Map<String, List<String>> loaded = new TreeMap<>();
            ecosystems.forEach((k, v) -> v.stream().filter(a -> !blocked.containsKey(a))
                    .forEach(a -> loaded.computeIfAbsent(k, x -> new ArrayList<>()).add(a)));
            ResolveClaims claims = ResolveClaims.read(gameDir, idResolver, loaded);
            // the 1.2.5 bridge moves its own blocks around these too: without StationAPI it had put 1.2.5's nether brick
            // on the number a player's Railcraft file names, and a crate of nether brick held Railcraft's loaders
            if (station || ecosystems.containsKey("bridge-1.2.5")) {
                ids.addAll(ResolveReserved.entries(claims, era125));
                claimed.putAll(ResolveReserved.claimed(claims));
            }
            ResolveCollisions.find(claims, idResolver, conflicts, refusals);
        } else if (identity() && ecosystems.containsKey("classic") && !classOwners.containsKey("IDResolver")) {
            ResolveCollisions.classicAlone(gameDir, this);
        } else if (era125) {
            ids.addAll(ResolveReserved.entries(null, true));
        }
        for (Map.Entry<String, List<String>> owned : classOwners.entrySet()) {
            List<String> owners = owned.getValue();
            if (owners.size() > 1) {
                conflicts.add(new String[] {"class", owned.getKey(), String.join(" ", owners),
                        "replaced by several jar-mods", (JarMods.listed(gameDir) ? "the last in jarmods.list wins: "
                        : "the last to go in wins: ") + owners.get(owners.size() - 1)});
            }
        }
        if (station && !classOwners.isEmpty()) {
            conflicts.add(new String[] {"class", "*", "classic stationapi",
                    "jar-mods replace game classes StationAPI mixes into",
                    "jar-mod copy, reshaped to the game's class shape, then mixins, then loader patches"});
            conflicts.add(new String[] {"registry", "stats blocks items", "classic stationapi",
                    "StationAPI freezes its registries before ModLoader starts",
                    "ModLoader starts before the freeze; its entries are named modloader:<kind>_<id>"});
        }
        if (station && (!classOwners.isEmpty() || ecosystems.containsKey("bridge-1.2.5"))) {
            conflicts.add(new String[] {"ids", "block 256-", "classic stationapi",
                    "StationAPI numbers its blocks above the protocol's byte",
                    "wide ids carry them to guests, whose chunks keep their high bytes (" + ResolveIds.WIDE + ")"});
        }
        boolean forge = false;
        for (List<String> owners : classOwners.values()) {
            for (String owner : owners) {
                forge |= owner.toLowerCase(java.util.Locale.ROOT).contains("forge");
            }
        }
        if (station && forge) {
            rules.add(new String[] {"mining", "StationAPI for the blocks its mods define, Forge for the others"});
        }
        ResolveOwners.ownersBeforeGame(gameDir, this);
        if (server && ecosystems.containsKey("bridge-1.2.5")) {
            for (String archive : ecosystems.get("bridge-1.2.5")) {
                refusals.add(new String[] {"bridge125.side", archive, "1.2.5 mods run on the client only. Use Launch host with the client files or remove this mod."});
            }
        }
    }

    /** The ecosystem an archive in {@code mods/} belongs to; null when no adapter would claim it. */
    static String kind(Path path) throws IOException {
        try (ZipFile zip = new ZipFile(path.toFile())) {
            ZipEntry fabric = zip.getEntry("fabric.mod.json");
            if (fabric != null) {
                if (zip.getEntry("META-INF/services/lazuria.api.Adapter") != null) {
                    return null;
                }
                return text(zip, fabric).contains("\"stationapi\"") ? "stationapi" : "fabric";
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
            }
        return null;
    }

    static String text(ZipFile zip, ZipEntry entry) throws IOException {
        try (InputStream in = zip.getInputStream(entry)) {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            for (int n = in.read(buffer); n >= 0; n = in.read(buffer)) {
                out.write(buffer, 0, n);
            }
            return new String(out.toByteArray(), StandardCharsets.ISO_8859_1);
        }
    }

    /** Stops the launch on a refused id or copy of a mod, naming each, before any game class. */
    public void refuseIds() {
        OldWorld old = OldWorld.of(this);
        List<String[]> others = new ArrayList<>(refusals);
        if (old != null) {
            others.removeAll(old.told);
            others.add(0, new String[] {"mods.same-mod-world", "saves", old.message()});
        }
        ResolveCollisions.refuse(others);
    }

    /** Writes the JSON plan and the human report into the game folder; returns the fingerprint. */
    public String write(Path gameDir) throws IOException {
        String fingerprint = fingerprint();
        Files.write(gameDir.resolve(PLAN), ResolveJson.plan(this, ResolveLastLaunch.read(gameDir, fingerprint))
                .getBytes(StandardCharsets.UTF_8));
        Files.write(gameDir.resolve(REPORT), report(fingerprint).getBytes(StandardCharsets.UTF_8));
        return fingerprint;
    }

    /** The plan's fingerprint: the SHA-256 of its JSON without what the last launch left ({@code last_launch}). */
    String fingerprint() {
        return sha256(ResolveJson.plan(this, null).getBytes(StandardCharsets.UTF_8));
    }

    /** The decisions a guest must share with its host ({@link ResolveLines#agreementOf}). */
    public String agreement() {
        return ResolveLines.agreementOf(this);
    }

    /** The human report: one line per decision ({@link ResolveLines#reportOf}). */
    public String report(String fingerprint) {
        return ResolveLines.reportOf(this, fingerprint);
    }

    static String sha256(byte[] bytes) {
        try {
            StringBuilder hex = new StringBuilder();
            for (byte b : MessageDigest.getInstance("SHA-256").digest(bytes)) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Ordered map helper for the JSON writer. */
    static Map<String, Object> object() {
        return new LinkedHashMap<>();
    }
}
