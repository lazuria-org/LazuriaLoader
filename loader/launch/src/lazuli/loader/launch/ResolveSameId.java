package lazuli.loader.launch;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * The same mod rule inside one ecosystem (loader/docs/RESOLVER.md, "The same mod"): two archives of {@code mods/}
 * that Fabric runs under one {@code fabric.mod.json} id (ModMenu Beta and Mod Menu Babric, both {@code modmenu}).
 * Fabric would keep one of them by its own order; here no copy wins by default either. {@code [mods.prefer]} names
 * the copy by its version ({@code modmenu = "1.8.5-beta.11"}), else a joining client's host does; else the launch is
 * refused with one fix line per copy. The other copies are not loaded, and the entrypoints other mods wrote for
 * them leave with them at the game's start (the hosting bridge's {@code ForeignEntrypoints}). No world can settle
 * it: a mod of one ecosystem keeps the same names and numbers whichever copy saved them.
 */
final class ResolveSameId {
    private ResolveSameId() {
    }

    /** The Fabric ids two or more archives of one family carry, to those archives. */
    static Map<String, List<ResolveModFiles>> sameIdGroups(List<ResolveModFiles> files) {
        Map<String, List<ResolveModFiles>> byId = new TreeMap<>();
        for (ResolveModFiles file : files) {
            if (file.fabricId != null) {
                byId.computeIfAbsent(ResolveMods.family(file.ecosystem) + " " + file.fabricId, k -> new ArrayList<>())
                        .add(file);
            }
        }
        Map<String, List<ResolveModFiles>> out = new TreeMap<>();
        byId.forEach((key, copies) -> {
            if (copies.size() > 1) {
                out.put(key.substring(key.indexOf(' ') + 1), copies);
            }
        });
        return out;
    }

    static void settleSameId(ResolveMods out, Map<String, List<ResolveModFiles>> groups, ResolvePrefs prefs,
            Map<String, String> host) {
        for (Map.Entry<String, List<ResolveModFiles>> group : groups.entrySet()) {
            String id = group.getKey();
            List<ResolveModFiles> copies = group.getValue();
            String family = ResolveMods.family(copies.get(0).ecosystem);
            TreeSet<String> versions = new TreeSet<>();
            StringBuilder proof = new StringBuilder();
            for (ResolveModFiles file : copies) {
                versions.add(version(file));
                proof.append(proof.length() == 0 ? "" : "; ").append(file.archive).append(" (").append(family)
                        .append(", fabric id ").append(id).append(", version ").append(version(file)).append(')');
            }
            out.evidence.add(id + ": " + proof);
            String by = prefs.prefer.containsKey(id) ? "[mods.prefer]" : "the host (" + ResolveSettle.HOST_PLAN + ")";
            String chosen = prefs.prefer.containsKey(id) ? prefs.prefer.get(id) : host.get(id);
            if (chosen == null || !versions.contains(chosen)) {
                refuse(out, id, family, versions, proof.toString(), chosen, by);
                continue;
            }
            List<String> kept = new ArrayList<>();
            List<String> lost = new ArrayList<>();
            for (ResolveModFiles file : copies) {
                boolean keep = version(file).equals(chosen) && kept.isEmpty();
                (keep ? kept : lost).add(file.archive);
                if (keep) {
                    out.kept.put(file.archive, id);
                } else {
                    out.blocked.put(file.archive, id);
                }
            }
            out.settled.put(id, new ResolveSettle.Settled(chosen, by, new ArrayList<>()));
            Map<String, Object> row = out.conflictExtra.computeIfAbsent(ResolveMods.KIND + " " + id,
                    k -> Resolve.object());
            row.put("copy", chosen);
            row.put("settled_by", by);
            row.put("kept", kept);
            row.put("not_loaded", lost);
            out.findings.add(new String[] {ResolveMods.KIND, id, String.join(" ", versions), "one mod in " + family
                    + " twice: the " + chosen + " copy runs", "kept " + String.join(" ", kept) + "; not loaded: "
                    + String.join(" ", lost) + " (settled by " + by + ")"});
        }
    }

    /** No choice, or one naming no copy: refused before any game class loads, one fix line per copy. */
    private static void refuse(ResolveMods out, String id, String family, TreeSet<String> versions, String proof,
            String chosen, String by) {
        List<Object> fixes = new ArrayList<>();
        StringBuilder lines = new StringBuilder();
        for (String version : versions) {
            fixes.add("[mods.prefer]\n" + id + " = \"" + version + "\"");
            lines.append(lines.length() == 0 ? "" : "; ").append("[mods.prefer] ").append(id).append(" = \"")
                    .append(version).append('"');
        }
        String code = chosen == null ? "mods.same-mod-unsettled"
                : by.startsWith("[") ? "mods.prefer" : "mods.same-mod-host";
        String reason = chosen == null
                ? "one mod twice in " + family + " (" + proof + "), and Fabric runs one copy of an id; choose it: "
                        + lines
                : by + " names " + id + " " + chosen + ", which has no copy here; its copies are " + String.join(" ",
                        versions);
        out.refusals.add(new String[] {code, id, reason});
        out.extra.computeIfAbsent(code + " " + id, k -> Resolve.object()).put("fixes", fixes);
    }

    /** A copy's name in the plan: its Fabric version (the same on host and guest), else its file's. */
    static String version(ResolveModFiles file) {
        return file.fabricVersion != null ? file.fabricVersion.replace(' ', '_')
                : file.archive.substring(file.archive.lastIndexOf('/') + 1).replace(' ', '_');
    }
}
