package lazuria.launch;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import lazuria.launch.worlds.WorldCopies;

/**
 * Which copy of a mod each world under {@code saves/} holds content of (docs/resolver/same-mod.md, "The same mod"),
 * each match named: a StationAPI copy's names ({@code coralreef:coral_brown}); a 1.2.5 copy's numbers, by the
 * numbers the last launch's record ({@code resolver-ids.txt}) gave its mod class; a classic copy's numbers, the
 * ones its mod class or its config file claims (ID Resolver, Forge and ModLoader files), as blocks and stacks of a
 * world StationAPI did not save or as {@code modloader:<kind>_<number>} of one it did; the entity and block entity
 * ids only one copy's classes spell as string literals, and no other archive of the game folder ({@code Bunny};
 * {@link ResolveSpelled}), a StationAPI copy's in a world StationAPI saved, a 1.2.5 copy's
 * where the record shows the bridge ran it; and the copy the last launch before the world's save ran
 * ({@link ResolveSettle#LAUNCHES}) or loaded ({@value #REPORT}). A number the record gave any 1.2.5 mod is that
 * mod's, whatever a classic claim says.
 */
final class ResolveWorlds {
    /** The loader's report of the last launch: the archives it loaded, by SHA-256. */
    static final String REPORT = "lazuria-loader-report.tsv";
    private ResolveWorlds() {
    }

    /** World (relative to the game folder) to mod to family to the evidence of that family's copy. */
    static Map<String, Map<String, Map<String, TreeSet<String>>>> held(Path gameDir, ResolveMods mods,
            Map<String, List<ResolveModFiles>> groups) throws IOException {
        Map<String, Map<String, Map<String, TreeSet<String>>>> out = new TreeMap<>();
        Path saves = gameDir.resolve("saves");
        if (groups.isEmpty() || !Files.isDirectory(saves)) {
            return out;
        }
        Set<String> known = new TreeSet<>(groups.keySet());
        mods.files.forEach(file -> known.addAll(ResolveMods.names(file)));
        Map<String, String> recorded = recorded125(gameDir, groups);
        Map<String, String> claimed = claimedClassic(gameDir, mods, groups);
        List<ResolveSettle.Launch> launches = ResolveSettle.launches(gameDir);
        Path report = gameDir.resolve(REPORT);
        Map<String, String> loaded = Files.isRegularFile(report) ? loaded(report, groups, gameDir) : null;
        long loadedAt = loaded == null ? 0 : Files.getLastModifiedTime(report).toMillis();
        try (DirectoryStream<Path> worlds = Files.newDirectoryStream(saves)) {
            for (Path world : worlds) {
                if (!Files.isRegularFile(world.resolve("level.dat"))) {
                    continue;
                }
                Map<String, Map<String, TreeSet<String>>> found = new TreeMap<>();
                String name = gameDir.relativize(world).toString().replace('\\', '/');
                Map<String, String> says = WorldCopies.of(world, known);
                if (says != null && groups.entrySet().stream().noneMatch(g -> unsaid(says, g.getKey(), g.getValue()))) {
                    said(says, groups, found);
                    if (!found.isEmpty()) {
                        out.put(name, found);
                    }
                    continue; // the world says it itself: nothing in its content counts
                }
                ResolveHeld held = ResolveHeld.read(world);
                ResolveSpelled spelled = new ResolveSpelled(gameDir, held.ids);
                numbers(held, recorded, found, "1.2.5 record");
                numbers(held, claimed, found, "claimed");
                for (Map.Entry<String, List<ResolveModFiles>> g : groups.entrySet()) {
                    names(gameDir, held, spelled, g.getKey(), g.getValue(), found, recorded.containsValue(g.getKey()
                            + " bridge-1.2.5"));
                }
                long saved = Files.getLastModifiedTime(world.resolve("level.dat")).toMillis();
                if (loaded != null && saved >= loadedAt) {
                    loaded.forEach((archive, mod) -> {
                        String family = groups.get(mod).stream().filter(f -> f.archive.equals(archive))
                                .map(f -> ResolveMods.family(f.ecosystem)).findFirst().orElse("");
                        add(found, mod, family, "saved after the launch that loaded " + archive + " (" + REPORT + ")");
                    });
                }
                ResolveSettle.Launch last = ResolveSettle.before(launches, saved);
                if (last != null) {
                    last.copies.forEach((mod, family) -> add(found, mod, family, "saved after the launch of "
                            + last.when + " that ran this copy (" + ResolveSettle.LAUNCHES + ")"));
                }
                if (says != null) {
                    found.keySet().removeIf(mod -> !groups.containsKey(mod) || !unsaid(says, mod, groups.get(mod)));
                    said(says, groups, found);
                }
                if (!found.isEmpty()) {
                    out.put(name, found);
                }
            }
        }
        return out;
    }

    /** Whether the world's file leaves out a mod in several ecosystems, shared since: its content is asked for that one. */
    private static boolean unsaid(Map<String, String> says, String mod, List<ResolveModFiles> copies) {
        return copies.size() > 1 && !says.containsKey(mod);
    }

    private static void said(Map<String, String> says, Map<String, List<ResolveModFiles>> groups,
            Map<String, Map<String, TreeSet<String>>> found) {
        says.forEach((mod, family) -> {
            if (groups.containsKey(mod)) {
                add(found, mod, family, WorldCopies.FILE);
            }
        });
    }

    /** The copies' archives (each to its mod) the last launch loaded, by SHA-256 in the loader's report. */
    private static Map<String, String> loaded(Path report, Map<String, List<ResolveModFiles>> groups, Path gameDir)
            throws IOException {
        Set<String> hashes = new java.util.HashSet<>();
        boolean archives = false;
        for (String line : Files.readAllLines(report, StandardCharsets.UTF_8)) {
            archives = line.startsWith("# ") ? line.equals("# archives") : archives;
            String[] f = line.split(" ");
            if (archives && f.length >= 3 && f[1].matches("[0-9a-f]{64}")) {
                hashes.add(f[1]);
            }
        }
        Map<String, String> out = new TreeMap<>();
        for (Map.Entry<String, List<ResolveModFiles>> g : groups.entrySet()) {
            for (ResolveModFiles copy : g.getValue()) {
                if (hashes.contains(Resolve.sha256(Files.readAllBytes(gameDir.resolve(copy.archive))))) {
                    out.put(copy.archive, g.getKey());
                }
            }
        }
        return out;
    }

    /** A copy's names in a StationAPI world, and the ids only its classes spell, of every archive of the game folder. */
    private static void names(Path gameDir, ResolveHeld held, ResolveSpelled literals, String mod,
            List<ResolveModFiles> copies, Map<String, Map<String, TreeSet<String>>> found, boolean bridged)
            throws IOException {
        // a StationAPI copy saves only in a world StationAPI saved; a 1.2.5 copy only where the bridge ran it
        Map<ResolveModFiles, Set<String>> spelled = new java.util.HashMap<>();
        List<Path> archives = new ArrayList<>();
        for (ResolveModFiles copy : copies) {
            archives.add(gameDir.resolve(copy.archive).normalize());
        }
        for (ResolveModFiles copy : copies) {
            String family = ResolveMods.family(copy.ecosystem);
            boolean ran = family.equals("classic") || held.station || (family.equals("bridge-1.2.5") && bridged);
            spelled.put(copy, ran ? literals.of(gameDir.resolve(copy.archive).normalize()) : new TreeSet<>());
            if (copy.fabricId != null && held.station) {
                for (String name : held.names) {
                    if (name.startsWith(copy.fabricId + ":")) {
                        add(found, mod, ResolveMods.family(copy.ecosystem), "name " + name);
                    }
                }
            }
        }
        for (ResolveModFiles copy : copies) {
            for (String id : spelled.get(copy)) {
                boolean only = true;
                for (ResolveModFiles other : copies) {
                    only &= other == copy || !spelled.get(other).contains(id);
                }
                if (only && !literals.elsewhere(id, archives)) {
                    add(found, mod, ResolveMods.family(copy.ecosystem), "id " + id);
                }
            }
        }
    }

    /** The held numbers each owner ({@code mod family}) has, as {@code <kind> <number>} keys. */
    private static void numbers(ResolveHeld held, Map<String, String> owners, Map<String, Map<String, TreeSet<String>>> found,
            String source) {
        owners.forEach((key, owner) -> {
            String[] k = key.split(" ");
            int n = Integer.parseInt(k[1]);
            String name = "modloader:" + k[0] + "_" + n;
            boolean hit = held.station ? held.names.contains(name)
                    : k[0].equals("block") ? held.blocks.get(n) : held.items.get(n);
            if (hit) {
                String[] o = owner.split(" ");
                add(found, o[0], o[1], (held.station ? name : k[0] + " " + n) + " (" + source + ")");
            }
        });
    }

    /** {@code <kind> <number>} to {@code <mod> bridge-1.2.5} of each number the last launch's record gave a 1.2.5 copy. */
    private static Map<String, String> recorded125(Path gameDir, Map<String, List<ResolveModFiles>> groups)
            throws IOException {
        Map<String, String> owners = new TreeMap<>();
        groups.forEach((mod, copies) -> copies.stream().filter(c -> c.ecosystem.equals("bridge-1.2.5"))
                .forEach(c -> c.modClasses.forEach(type -> owners.put(type, mod))));
        Map<String, String> out = new TreeMap<>();
        given125(gameDir).forEach((number, owner) -> {
            if (owners.containsKey(owner)) {
                out.put(number, owners.get(owner) + " bridge-1.2.5");
            }
        });
        return out;
    }

    /** {@code <kind> <number>} to the mod class of each number the last launch's record gave a 1.2.5 mod. */
    private static Map<String, String> given125(Path gameDir) throws IOException {
        Map<String, String> out = new TreeMap<>();
        for (String line : ResolveIds.lastRecord(gameDir)) {
            String[] part = line.split(" ");
            if (part.length == 3 && part[2].startsWith("bridge-1.2.5:") && part[1].matches("\\d+")) {
                String owner = part[2].substring("bridge-1.2.5:".length());
                out.put(part[0] + " " + part[1], owner.substring(owner.lastIndexOf('.') + 1));
                if (part[0].equals("block")) { // a chest holds the block as the item of its number
                    out.put("item " + part[1], owner.substring(owner.lastIndexOf('.') + 1));
                }
            }
        }
        return out;
    }

    /**
     * {@code <kind> <number>} to {@code <mod> classic} of each number a classic copy's mod class or config claims, and
     * no other mod: of several that ask for one number, ID Resolver gives it to any (the Aether's glass on the number
     * Advanced Machines asks for), so a block of that number is no evidence of whose it is.
     */
    private static Map<String, String> claimedClassic(Path gameDir, ResolveMods mods,
            Map<String, List<ResolveModFiles>> groups) throws IOException {
        Map<String, String> names = new TreeMap<>();
        groups.forEach((mod, copies) -> copies.stream().filter(c -> c.ecosystem.equals("classic"))
                .forEach(c -> c.modClasses.forEach(type -> names.put(type, mod))));
        Map<String, String> out = new TreeMap<>();
        if (names.isEmpty()) {
            return out;
        }
        // a mod with one copy (Railcraft) holds numbers a classic copy that does not run once claimed
        Map<String, String> given = given125(gameDir);
        boolean idResolver = mods.files.stream().anyMatch(f -> f.classes.contains("IDResolver"));
        Map<String, List<String>> classic = new TreeMap<>();
        mods.files.stream().filter(f -> f.ecosystem.equals("classic"))
                .forEach(f -> classic.computeIfAbsent("classic", k -> new ArrayList<>()).add(f.archive));
        Set<String> others = new java.util.HashSet<>();
        for (ResolveClaims.Claim c : ResolveClaims.read(gameDir, idResolver, classic).claims) {
            if (c.source.equals(ResolveClaims.ASKED_SOURCE)) { // a number only reserved is no copy's content
                continue;
            }
            String mod = owner(c.owner, names);
            String key = c.kind + " " + c.number;
            if (mod == null) {
                if (!c.owner.startsWith("era125/") && !c.owner.equals(ResolveClaims.RECORD_SOURCE)) {
                    others.add(key);
                }
            } else if (!given.containsKey(key) && !ResolveCollisions.game(key)) {
                String before = out.put(key, mod + " classic");
                if (before != null && !before.equals(mod + " classic")) {
                    others.add(key);
                }
            }
        }
        out.keySet().removeAll(others);
        return out;
    }

    /** The duplicated mod a claim's owner names: its mod class, or a config file named for it outside era125/. */
    private static String owner(String owner, Map<String, String> names) {
        if (names.containsKey(owner)) {
            return names.get(owner);
        }
        if (owner.startsWith("era125/") || owner.contains("!") || owner.equals(ResolveClaims.RECORD_SOURCE)
                || owner.startsWith("mod_")) { // another mod class (mod_Nether is not mod_NetherStorage)
            return null;
        }
        String file = ResolveClaims.mod(owner);
        for (Map.Entry<String, String> e : names.entrySet()) {
            String type = e.getKey().substring(4).toLowerCase(java.util.Locale.ROOT);
            if (file.length() >= 3 && type.length() >= 3 && ResolveClaims.sameMod(file, type)) {
                return e.getValue();
            }
        }
        return null;
    }

    private static void add(Map<String, Map<String, TreeSet<String>>> found, String mod, String family, String what) {
        found.computeIfAbsent(mod, k -> new TreeMap<>()).computeIfAbsent(family, k -> new TreeSet<>()).add(what);
    }
}
