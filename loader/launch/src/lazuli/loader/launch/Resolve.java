package lazuli.loader.launch;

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
 * class loads (loader/docs/RESOLVER.md). It names the ecosystems present, who owns each game class
 * a jar-mod replaces, who decides each contested rule, and each conflict with its resolution or a
 * refusal. With one ecosystem the plan is the identity: it changes nothing.
 */
public final class Resolve {
    public static final String SCHEMA = "lazuli.resolve.v1";
    public static final String PLAN = "resolver-plan.json";
    public static final String REPORT = "resolver-report.txt";
    /** The plan's fingerprint (SHA-256 of the JSON), for the host to send to guests. */
    public static final String FINGERPRINT = "lazuli.loader.resolve.fingerprint";
    /** The plan's lines host and guest must share ({@link #agreement}), for the host's first packet. */
    public static final String AGREEMENT = "lazuli.loader.resolve.agreement";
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

    private Resolve() {
    }

    /** {@code Launch resolve [--dry-run] [--server] --gameDir DIR}: writes and prints the plan. */
    static void main(String[] args) throws IOException {
        Path dir = Launch.gameDir(args);
        Resolve plan = plan(dir, java.util.Arrays.asList(args).contains("--server"));
        String fingerprint = plan.write(dir);
        System.out.print(plan.report(fingerprint));
        if (!plan.refusals.isEmpty()) {
            System.exit(1);
        }
    }

    /** The plan for the game folder on the given side. */
    public static Resolve plan(Path gameDir, boolean server) throws IOException {
        Resolve plan = new Resolve();
        List<String> jarMods = new ArrayList<>();
        Path list = gameDir.resolve("jarmods.list");
        if (Files.isRegularFile(list)) {
            for (String line : Files.readAllLines(list, StandardCharsets.UTF_8)) {
                String entry = line.trim();
                if (!entry.isEmpty() && !entry.startsWith("#") && Files.isRegularFile(gameDir.resolve(entry))) {
                    jarMods.add(entry);
                }
            }
        }
        for (String entry : jarMods) {
            plan.add("classic", entry);
            for (String name : entries(gameDir.resolve(entry))) {
                if (name.endsWith(".class") && !name.startsWith("META-INF/")) {
                    plan.classOwners.computeIfAbsent(name.substring(0, name.length() - 6), k -> new ArrayList<>())
                            .add(entry);
                }
            }
        }
        Path mods = gameDir.resolve("mods");
        if (Files.isDirectory(mods)) {
            try (DirectoryStream<Path> stream = Files.newDirectoryStream(mods)) {
                for (Path path : stream) {
                    String name = path.getFileName().toString();
                    if (Files.isRegularFile(path) && (name.endsWith(".jar") || name.endsWith(".zip"))) {
                        String kind = kind(path);
                        if (kind != null) {
                            plan.add(kind, "mods/" + name);
                        }
                        if ("bridge-1.2.5".equals(kind)) {
                            plan.mods125.add(sha256(Files.readAllBytes(path)));
                        }
                    }
                }
            }
        }
        plan.decide(gameDir, server);
        return plan;
    }

    /** Whether the plan changes nothing: at most one ecosystem is installed. */
    public boolean identity() {
        return ecosystems.size() <= 1;
    }

    private void add(String ecosystem, String archive) {
        List<String> archives = ecosystems.computeIfAbsent(ecosystem, k -> new ArrayList<>());
        archives.add(archive);
        java.util.Collections.sort(archives);
    }

    private void decide(Path gameDir, boolean server) throws IOException {
        ids.addAll(ResolveIds.plan(ecosystems.keySet()));
        boolean station = ecosystems.containsKey("stationapi");
        if (!identity() && ecosystems.containsKey("classic")) {
            boolean idResolver = classOwners.containsKey("IDResolver");
            ResolveClaims claims = ResolveClaims.read(gameDir, idResolver, ecosystems.getOrDefault("bridge-1.2.5", new ArrayList<>()));
            if (station) {
                ids.addAll(ResolveReserved.entries(claims));
                claimed.putAll(ResolveReserved.claimed(claims));
            }
            ResolveCollisions.find(claims, idResolver, conflicts, refusals);
        }
        for (Map.Entry<String, List<String>> owned : classOwners.entrySet()) {
            List<String> owners = owned.getValue();
            if (owners.size() > 1) {
                conflicts.add(new String[] {"class", owned.getKey(), String.join(" ", owners),
                        "replaced by several jar-mods", "the last in jarmods.list wins: " + owners.get(owners.size() - 1)});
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
        if (server && ecosystems.containsKey("bridge-1.2.5")) {
            for (String archive : ecosystems.get("bridge-1.2.5")) {
                refusals.add(new String[] {"bridge125.side", archive, "1.2.5 mods run on the client only"});
            }
        }
    }

    /** The ecosystem an archive in {@code mods/} belongs to; null when no adapter would claim it. */
    static String kind(Path path) throws IOException {
        try (ZipFile zip = new ZipFile(path.toFile())) {
            ZipEntry fabric = zip.getEntry("fabric.mod.json");
            if (fabric != null) {
                if (zip.getEntry("META-INF/services/lazuli.loader.spi.Adapter") != null) {
                    return null;
                }
                return text(zip, fabric).contains("\"stationapi\"") ? "stationapi" : "fabric";
            }
            for (Enumeration<? extends ZipEntry> e = zip.entries(); e.hasMoreElements();) {
                ZipEntry entry = e.nextElement();
                String name = entry.getName();
                if (name.startsWith("mod_") && name.endsWith(".class") && name.indexOf('/') < 0) {
                    // the 1.2.5 BaseMod shape declares getVersion(); Beta's declares Version()
                    return text(zip, entry).contains("getVersion") ? "bridge-1.2.5" : "classic";
                }
            }
        } catch (java.util.zip.ZipException unreadable) {
            return null;
        }
        return null;
    }

    private static List<String> entries(Path archive) throws IOException {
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

    /** Stops the launch on a refused id (two classic mods claim one number), naming each, before any game class. */
    public void refuseIds() {
        ResolveCollisions.refuse(refusals);
    }

    /** Writes the JSON plan and the human report into the game folder; returns the fingerprint. */
    public String write(Path gameDir) throws IOException {
        byte[] json = ResolveJson.plan(this).getBytes(StandardCharsets.UTF_8);
        String fingerprint = sha256(json);
        Files.write(gameDir.resolve(PLAN), json);
        Files.write(gameDir.resolve(REPORT), report(fingerprint).getBytes(StandardCharsets.UTF_8));
        return fingerprint;
    }

    /**
     * The decisions a guest must share with its host, without file names (two machines name the same
     * archive differently): the ecosystems, each conflict's kind, subject and reason, each rule and
     * each refusal, under a first line with their SHA-256; with 1.2.5 mods, each 1.2.5 archive's
     * SHA-256, the mod set the 1.2.5 channel is opened for. Empty for an identity plan without 1.2.5
     * mods, so a single ecosystem's login is unchanged.
     */
    public String agreement() {
        if (identity() && mods125.isEmpty()) {
            return "";
        }
        StringBuilder lines = new StringBuilder("plan ecosystems " + String.join(" ", ecosystems.keySet()) + "\n");
        // the 1.2.5 custom payload channel exists only for this mod set (BRIDGE_125.md, "Multiplayer")
        mods125.forEach(mod -> lines.append(MODS_125).append(mod).append('\n'));
        for (String[] c : conflicts) {
            if (c[0].equals(ResolveCollisions.CONFLICT)) {
                continue; // read from each machine's own files; the id tables compare the numbers themselves
            }
            lines.append("plan conflict ").append(c[0]).append(' ').append(c[1]).append(": ").append(c[3]).append('\n');
        }
        ResolveIds.lines(ids, lines);
        for (String[] r : rules) {
            lines.append("plan rule ").append(r[0]).append(": ").append(r[1]).append('\n');
        }
        for (String[] r : refusals) {
            lines.append("plan refused ").append(r[0]).append(": ").append(r[2]).append('\n');
        }
        return "plan fingerprint " + sha256(lines.toString().getBytes(StandardCharsets.UTF_8)) + "\n" + lines;
    }

    /** The human report: one line per decision. */
    public String report(String fingerprint) {
        StringBuilder out = new StringBuilder();
        out.append(SCHEMA).append(' ').append(identity() ? "identity" : "resolved").append(' ')
                .append(fingerprint).append('\n');
        for (Map.Entry<String, List<String>> e : ecosystems.entrySet()) {
            out.append("ecosystem ").append(e.getKey()).append(' ').append(String.join(" ", e.getValue())).append('\n');
        }
        for (String[] c : conflicts) {
            out.append("conflict ").append(c[0]).append(' ').append(c[1]).append(": ").append(c[3]).append(" -> ")
                    .append(c[4]).append('\n');
        }
        for (String[] i : ids) {
            out.append("ids ").append(i[0]).append(' ').append(i[1]).append(' ').append(i[2]).append(": ").append(i[3])
                    .append('\n');
        }
        for (String[] r : rules) {
            out.append("rule ").append(r[0]).append(": ").append(r[1]).append('\n');
        }
        for (String[] r : refusals) {
            out.append("refused ").append(r[0]).append(' ').append(r[1]).append(": ").append(r[2]).append('\n');
        }
        out.append(refusals.size()).append(" unresolved\n");
        return out.toString();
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
