package lazuria.launch;

import java.io.IOException;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The archives that only extend a copy the same-mod rule blocks ({@link ResolveMods}) are not loaded with it,
 * each by its evidence: a Fabric mod that requires a blocked mod's id ({@code depends}), or with a class that
 * extends or implements a class only the blocked archives define; a classic or 1.2.5 archive whose mod class, or a
 * tenth of its classes, does; a classic archive with no mod class of its own whose named classes all
 * belong to the blocked copy (a patch of it); a classic or 1.2.5 archive whose started code names a class only the
 * blocked archives define, or one of theirs it finds only as another mod's copy ({@link ResolveRefs#borrowed}), out of an {@code isModLoaded} guard or a linkage catch ({@link ResolveRefs}). Repeated
 * until nothing more is blocked.
 */
final class ResolveExtenders {
    private ResolveExtenders() {
    }

    static void blockExtenders(Path gameDir, ResolveMods mods) throws IOException {
        Set<ResolveModFiles> read = new HashSet<>();
        for (boolean more = !mods.blocked.isEmpty(); more;) {
            more = false;
            for (ResolveModFiles file : mods.files) {
                if (mods.blocked.containsKey(file.archive)) {
                    continue;
                }
                String reason = file.fabricId != null ? requires(file, mods) : null;
                reason = reason != null ? reason : extendsBlocked(gameDir, file, mods, read);
                List<String> by = reason == null ? null : blockedBy(file, reason, mods);
                if (reason != null && mods.kept.containsKey(file.archive)) {
                    // the copy the rule keeps needs a copy it blocks: fail closed, naming both
                    String mod = mods.kept.get(file.archive);
                    String needed = by.isEmpty() ? "" : mods.blocked.get(by.get(0));
                    String fix = ResolveSettle.fix(mod, ResolveMods.family(file.ecosystem)) + "\n" + needed + " = \""
                            + (file.ecosystem.equals("bridge-1.2.5") ? "1.2.5" : ResolveMods.family(file.ecosystem)) + "\"";
                    mods.refusals.add(new String[] {"mods.same-mod-needs", mod, file.archive + " " + reason
                            + ", whose copy here is not loaded; keep both mods' copies in one ecosystem: "
                            + fix.replace("\n", " ")});
                    Map<String, Object> extra = mods.extra.computeIfAbsent("mods.same-mod-needs " + mod,
                            k -> Resolve.object());
                    extra.put("fixes", java.util.Collections.singletonList(fix.replaceFirst("\\] ", "]\n")));
                    extra.put("blocked_by", by);
                    mods.blocked.put(file.archive, mods.kept.remove(file.archive));
                    more = true;
                } else if (reason != null) {
                    String name = name(file);
                    mods.blocked.put(file.archive, name);
                    mods.evidence.add(name + ": " + file.archive + " " + reason);
                    mods.findings.add(new String[] {ResolveMods.KIND, name, file.ecosystem,
                            reason + ", which is not loaded",
                            "not loaded: " + file.archive});
                    mods.conflictExtra.computeIfAbsent(ResolveMods.KIND + " " + name, k -> Resolve.object())
                            .put("blocked_by", by);
                    more = true;
                }
            }
        }
    }

    /** The blocked archives the reason names: those with the required Fabric id, or holding the extended class. */
    private static List<String> blockedBy(ResolveModFiles file, String reason, ResolveMods mods) {
        List<String> out = new java.util.ArrayList<>();
        String id = reason.startsWith("requires ") ? reason.substring(9) : null;
        String type = reason.contains("extends ") || reason.startsWith("references ")
                ? reason.replaceAll("^.*(?:extends|references) (\\S+) of .*$", "$1").replace('.', '/') : null;
        String patched = reason.startsWith("patches ") ? reason.substring(8) : null;
        for (ResolveModFiles other : type != null ? holders(type, mods.files, file) : mods.files) {
            boolean named = id != null ? id.equals(other.fabricId) : type != null ? other.classes.contains(type)
                    : patched != null && patched.equals(mods.blocked.get(other.archive))
                            && ResolveMods.family(other.ecosystem).equals(ResolveMods.family(file.ecosystem));
            if (named && other != file && mods.blocked.containsKey(other.archive)) {
                out.add(other.archive);
            }
        }
        return out;
    }

    /** {@code requires <id>} when the Fabric mod requires the id of a blocked archive no loaded archive has. */
    private static String requires(ResolveModFiles file, ResolveMods mods) {
        for (String id : file.depends) {
            boolean blocked = false;
            boolean loaded = false;
            for (ResolveModFiles other : mods.files) {
                if (id.equals(other.fabricId)) {
                    blocked |= mods.blocked.containsKey(other.archive);
                    loaded |= !mods.blocked.containsKey(other.archive);
                }
            }
            if (blocked && !loaded) {
                return "requires " + id;
            }
        }
        return null;
    }

    /** {@code extends <class> of <mod>}, or {@code patches <mod>}, else null. */
    private static String extendsBlocked(Path gameDir, ResolveModFiles file, ResolveMods mods,
            Set<ResolveModFiles> read) throws IOException {
        String family = ResolveMods.family(file.ecosystem);
        Set<String> kept = new HashSet<>();
        ResolveModFiles patched = null;
        List<ResolveModFiles> blocked = new java.util.ArrayList<>();
        // jar-mods merge in their order, the last copy of a class winning: a kept jar-mod's stub (under half
        // the members, a copy another mod compiled against) that a blocked jar-mod's replaced does not stand for it
        java.util.Map<String, ResolveModFiles> lastJar = new java.util.HashMap<>();
        mods.files.stream().filter(f -> f.jarMod).forEach(f -> f.classes.forEach(c -> lastJar.put(c, f)));
        for (ResolveModFiles other : mods.files) {
            if (!ResolveMods.family(other.ecosystem).equals(family) || other == file) {
                continue;
            }
            if (mods.blocked.containsKey(other.archive)) {
                blocked.add(other);
                continue;
            }
            for (String c : other.classes) {
                ResolveModFiles last = lastJar.get(c);
                if (!other.jarMod || !mods.blocked.containsKey(last.archive)
                        || 2 * ResolveRefs.members(gameDir, other.archive, c) >= ResolveRefs.members(gameDir, last.archive, c)) {
                    kept.add(c);
                }
            }
        }
        if (blocked.isEmpty()) {
            return null;
        }
        kept.addAll(file.classes);
        for (ResolveModFiles other : blocked) {
            if (file.modClasses.isEmpty() && family.equals("classic") && patches(file, other)) {
                patched = other;
            }
        }
        if (patched != null) {
            return "patches " + mods.blocked.get(patched.archive);
        }
        if (read.add(file)) {
            file.readSupers(gameDir);
        }
        Set<String> only = new HashSet<>();
        blocked.forEach(other -> other.classes.stream().filter(c -> !kept.contains(c) && !game(c)).forEach(only::add));
        Set<String> asked = new HashSet<>(only);
        asked.addAll(ResolveRefs.borrowed(file, blocked, mods.files));
        asked.removeIf(ResolveExtenders::game);
        java.util.Map<String, String> memo = new java.util.HashMap<>();
        int dependent = 0;
        String example = null;
        boolean entry = false;
        for (String type : file.supers.keySet()) {
            String parent = needs(type, file, only, memo, 0);
            if (parent != null) {
                dependent++;
                example = example == null || file.entryClasses.contains(type) ? parent : example;
                entry |= file.entryClasses.contains(type);
            }
        }
        if (example == null) {
            return references(gameDir, file, asked, blocked, mods);
        }
        String owner = null;
        for (ResolveModFiles other : blocked) {
            owner = owner == null && other.classes.contains(example) ? mods.blocked.get(other.archive) : owner;
        }
        String reason = (entry ? "its entry class extends " : "extends ") + example.replace('/', '.') + " of " + owner;
        // a classic or 1.2.5 archive with a few classes for another mod (under a tenth) is no extension of it: a
        // compat shim its mod class loads only when that mod is there. Fabric verifies an entrypoint's code, and
        // loads each class it names: one such class stops the mod at start
        boolean fabric = ResolveMods.family(file.ecosystem).equals("stationapi");
        if (!entry && !fabric && dependent * 10 < file.supers.size()) {
            String[] soft = {ResolveMods.KIND, name(file), file.ecosystem, dependent + " of its " + file.supers.size()
                    + " classes " + reason + ", which is not loaded", "kept " + file.archive + ": those classes fail if used"};
            if (mods.findings.stream().noneMatch(f -> f[4].equals(soft[4]))) {
                mods.findings.add(soft);
            }
            return references(gameDir, file, asked, blocked, mods);
        }
        return reason;
    }

    /**
     * {@code references <class> of <mod> from <class>} when a class the archive's start reaches names a class only
     * the blocked archives define, or borrowed of them, out of any guard ({@link ResolveRefs}); the guarded ones are logged, and kept.
     */
    private static String references(Path gameDir, ResolveModFiles file, Set<String> only, List<ResolveModFiles> blocked,
            ResolveMods mods) throws IOException {
        if (ResolveMods.family(file.ecosystem).equals("stationapi")) {
            return null; // a Fabric mod names what it needs in its depends
        }
        ResolveRefs.Found found = file.references.get(only);
        if (found == null) {
            found = ResolveRefs.hardReference(gameDir, file, only);
            file.references.put(new HashSet<>(only), found);
        }
        String[] hard = found.hard;
        String to = hard != null ? hard[1] : found.soft.isEmpty() ? null : found.soft.first().split(" ")[0];
        String owner = null;
        if (to != null) {
            owner = mods.blocked.get(holders(to.replace('.', '/'), blocked, file).get(0).archive);
        }
        if (hard != null) {
            return "references " + hard[1].replace('/', '.') + " of " + owner + " from " + hard[0].replace('/', '.');
        }
        String line = name(file) + ": " + file.archive + " references " + String.join("; ", found.soft) + " of " + owner
                + ": kept";
        if (to != null && !mods.evidence.contains(line)) {
            mods.evidence.add(line);
        }
        return null;
    }

    /** The archives that hold the class, the one its package is of first. */
    private static List<ResolveModFiles> holders(String type, List<ResolveModFiles> archives, ResolveModFiles asking) {
        List<ResolveModFiles> out = new java.util.ArrayList<>(archives);
        out.removeIf(other -> !other.classes.contains(type));
        ResolveModFiles owner = type.indexOf('/') > 0 ? ResolveRefs.owner(type, out, asking.ecosystem) : null;
        if (owner != null) {
            out.remove(owner);
            out.add(0, owner);
        }
        return out;
    }

    /** The blocked class a class's super chain in the archive reaches, else null. */
    private static String needs(String type, ResolveModFiles file, Set<String> only, java.util.Map<String, String> memo,
            int depth) {
        if (memo.containsKey(type) || depth > 32) {
            return memo.get(type);
        }
        memo.put(type, null);
        String found = null;
        for (String parent : file.supers.getOrDefault(type, java.util.Collections.emptyList())) {
            found = found != null ? found : only.contains(parent) ? parent
                    : file.supers.containsKey(parent) ? needs(parent, file, only, memo, depth + 1) : null;
        }
        memo.put(type, found);
        return found;
    }

    /** A game class (Beta's short official names) or the platform's: present whatever the plan blocks. */
    private static boolean game(String type) {
        return type.matches("[a-z]{1,3}(\\$.*)?") || type.startsWith("java/") || type.startsWith("net/minecraft/");
    }

    static String name(ResolveModFiles file) {
        return file.fabricId != null ? file.fabricId : file.modClasses.isEmpty() ? file.archive : file.modClasses.first();
    }

    /** Whether each named class of the archive (not the game's short official names) is one the other holds. */
    private static boolean patches(ResolveModFiles file, ResolveModFiles other) {
        boolean any = false;
        for (String type : file.classes) {
            if (game(type)) {
                continue;
            }
            if (!other.classes.contains(type)) {
                return false;
            }
            any = true;
        }
        return any;
    }
}
