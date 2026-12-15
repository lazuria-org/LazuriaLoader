package lazuli.loader.launch;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * The archives a copy left out takes with it ({@link ResolveExtenders}) hold content too (loader/docs/RESOLVER.md,
 * "The same mod"): a saved world that holds content of one of them (MangoPack's Equivalent Exchange, which reads
 * classic IC2's classes) refuses the choice that leaves it out, as it refuses one that leaves out a copy it holds.
 * Each archive is asked as the worlds ask a copy ({@link ResolveWorlds}): its numbers, the ids only it spells, the
 * launch that loaded it.
 */
final class ResolveDependents {
    private ResolveDependents() {
    }

    /** Each of the archives a world holds content of, to {@code <world> holds <name>'s content (<evidence>)}. */
    static Map<String, String> held(Path gameDir, ResolveMods mods, Collection<?> archives) throws IOException {
        Map<String, List<ResolveModFiles>> groups = new TreeMap<>();
        Map<String, String> archive = new TreeMap<>();
        for (ResolveModFiles file : mods.files) {
            if (archives.contains(file.archive)) {
                groups.put(ResolveExtenders.name(file), Collections.singletonList(file));
                archive.put(ResolveExtenders.name(file), file.archive);
            }
        }
        Map<String, String> out = new TreeMap<>();
        if (groups.isEmpty()) {
            return out;
        }
        ResolveWorlds.held(gameDir, mods, groups).forEach((world, found) -> found.forEach((name, families) -> {
            TreeSet<String> evidence = new TreeSet<>();
            families.values().forEach(evidence::addAll);
            if (archive.containsKey(name) && !out.containsKey(archive.get(name))) {
                out.put(archive.get(name), world + " holds " + name + "'s content (" + ResolveSettle.some(evidence) + ")");
            }
        }));
        return out;
    }

    /**
     * Refuses the plan's settled choices that leave out an archive a world holds content of: the mod whose copy the
     * choice left out, and the line that keeps it, are found through what blocked each archive.
     */
    static void refuseHeldDependents(Path gameDir, ResolveMods mods, Collection<String> copies) throws IOException {
        List<String> dependents = new ArrayList<>();
        mods.blocked.keySet().stream().filter(a -> !copies.contains(a)).forEach(dependents::add);
        for (Map.Entry<String, String> held : held(gameDir, mods, dependents).entrySet()) {
            String root = held.getKey();
            for (int depth = 0; depth < 32 && !copies.contains(root); depth++) {
                Object by = mods.conflictExtra.getOrDefault(ResolveMods.KIND + " " + mods.blocked.get(root),
                        Resolve.object()).get("blocked_by");
                root = by instanceof List && !((List<?>) by).isEmpty() ? String.valueOf(((List<?>) by).get(0)) : root;
            }
            String copy = root;
            String mod = mods.blocked.get(copy);
            String family = mods.files.stream().filter(f -> f.archive.equals(copy)).map(f -> ResolveMods.family(
                    f.ecosystem)).findFirst().orElse("");
            ResolveSettle.Settled settled = mods.settled.get(mod);
            String name = mods.blocked.get(held.getKey());
            mods.refusals.add(new String[] {"mods.same-mod-world", name, held.getValue() + ", which leaves with "
                    + mod + "'s " + family + " copy (" + (settled == null ? "" : "settled by " + settled.by)
                    + "); keep it with " + ResolveSettle.fix(mod, family)});
            mods.extra.computeIfAbsent("mods.same-mod-world " + name, k -> Resolve.object()).put("fixes",
                    new ArrayList<Object>(Collections.singletonList(ResolveSettle.toml(mod, family))));
        }
    }
}
