package lazuria.launch;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** The resolver's plan as {@code lazuria.resolve.v1} JSON; the schema is in docs/resolver/README.md. */
final class ResolveJson {
    private ResolveJson() {
    }

    /** The plan; with {@code lastLaunch}, its {@code last_launch} section ({@link ResolveLastLaunch}). */
    static String plan(Resolve plan, Map<String, Object> lastLaunch) {
        Map<String, Object> root = Resolve.object();
        root.put("schema", Resolve.SCHEMA);
        root.put("identity", plan.identity());
        root.put("ecosystems", plan.ecosystems);
        Map<String, Object> ids = Resolve.object();
        ids.put("planned", !plan.ids.isEmpty());
        ids.put("entries", rows(plan.ids, "kind", "id", "owner", "status"));
        root.put("ids", ids);
        List<Object> classes = new ArrayList<>();
        boolean station = plan.ecosystems.containsKey("stationapi");
        for (Map.Entry<String, List<String>> e : plan.classOwners.entrySet()) {
            Map<String, Object> entry = Resolve.object();
            entry.put("class", e.getKey());
            List<String> order = new ArrayList<>();
            for (String owner : e.getValue()) {
                order.add("replace " + owner);
            }
            if (station) {
                order.add("compat reshape");
                order.add("mixins");
                order.add("patch");
            }
            entry.put("order", order);
            classes.add(entry);
        }
        root.put("classes", classes);
        root.put("rules", rows(plan.rules, "rule", "authority"));
        List<Object> conflicts = rows(plan.conflicts, "kind", "subject", "claims", "reason", "resolution");
        for (int i = 0; i < conflicts.size(); i++) {
            Map<String, Object> entry = fields(conflicts.get(i));
            String[] c = plan.conflicts.get(i);
            // a fixed arrangement between the ecosystems, or a clash between mods
            boolean fixed = c[0].equals("registry") || c[0].equals("ids") || c[0].equals("class") && c[1].equals("*")
                    || c[0].startsWith("classes.");
            entry.put("category", fixed ? "arrangement" : "clash");
            entry.putAll(plan.conflictFields.getOrDefault(c[0] + " " + c[1], Resolve.object()));
            conflicts.set(i, entry);
        }
        root.put("conflicts", conflicts);
        List<Object> refusals = new ArrayList<>();
        for (String[] r : plan.refusals) {
            Map<String, Object> entry = Resolve.object();
            entry.put("code", r[0]);
            entry.put("subject", r[1]);
            entry.put("reason", r[2]);
            entry.put("claims", r[0].equals(ResolveCollisions.REFUSAL) && r[2].startsWith("claimed by ")
                    ? r[2].substring("claimed by ".length()) : "");
            entry.put("fixes", new ArrayList<>());
            entry.putAll(plan.refusalFields.getOrDefault(r[0] + " " + r[1], Resolve.object()));
            Object fixes = entry.get("fixes");
            if (fixes instanceof List && ((List<?>) fixes).size() == 1) {
                entry.put("fix", ((List<?>) fixes).get(0));
            }
            refusals.add(entry);
        }
        if (!plan.warnings.isEmpty()) {
            root.put("warnings", plan.warnings);
        }
        root.put("refusals", refusals);
        if (!plan.sameMod.isEmpty()) {
            Map<String, Object> sameMod = Resolve.object();
            sameMod.put("blocked", plan.blocked);
            sameMod.put("evidence", plan.sameMod);
            Map<String, Object> settled = Resolve.object();
            plan.settled.forEach((mod, s) -> {
                Map<String, Object> entry = Resolve.object();
                entry.put("copy", s.family);
                entry.put("by", s.by);
                entry.put("evidence", s.evidence);
                settled.put(mod, entry);
            });
            sameMod.put("settled", settled);
            Map<String, Object> files = Resolve.object();
            plan.folders.forEach((mod, copies) -> {
                List<Object> rows = new ArrayList<>();
                for (ResolveFolders.Copy f : copies) {
                    Map<String, Object> row = Resolve.object();
                    row.put("archive", f.archive);
                    row.put("copy", f.family);
                    row.put("folder", f.folder.isEmpty() ? "." : f.folder);
                    rows.add(row);
                }
                files.put(mod, rows);
            });
            sameMod.put("files", files);
            root.put("same_mod", sameMod);
        }
        root.put("names", plan.names);
        if (lastLaunch != null) {
            root.put("last_launch", lastLaunch);
        }
        StringBuilder out = new StringBuilder();
        write(root, out);
        return out.append('\n').toString();
    }

    private static Map<String, Object> fields(Object row) {
        Map<String, Object> out = Resolve.object();
        ((Map<?, ?>) row).forEach((k, v) -> out.put(String.valueOf(k), v));
        return out;
    }

    private static List<Object> rows(List<String[]> rows, String... keys) {
        List<Object> out = new ArrayList<>();
        for (String[] row : rows) {
            Map<String, Object> entry = Resolve.object();
            for (int i = 0; i < keys.length; i++) {
                entry.put(keys[i], row[i]);
            }
            out.add(entry);
        }
        return out;
    }

    private static void write(Object value, StringBuilder out) {
        if (value instanceof Map) {
            out.append('{');
            boolean first = true;
            for (Map.Entry<?, ?> e : ((Map<?, ?>) value).entrySet()) {
                out.append(first ? "" : ",");
                first = false;
                string(String.valueOf(e.getKey()), out);
                out.append(':');
                write(e.getValue(), out);
            }
            out.append('}');
        } else if (value instanceof List) {
            out.append('[');
            boolean first = true;
            for (Object item : (List<?>) value) {
                out.append(first ? "" : ",");
                first = false;
                write(item, out);
            }
            out.append(']');
        } else if (value instanceof Boolean || value instanceof Number) {
            out.append(value);
        } else {
            string(String.valueOf(value), out);
        }
    }

    private static void string(String s, StringBuilder out) {
        out.append('"');
        for (char c : s.toCharArray()) {
            if (c == '"' || c == '\\') {
                out.append('\\').append(c);
            } else if (c == '\n') {
                out.append("\\n");
            } else if (c < 0x20) {
                out.append(String.format("\\u%04x", (int) c));
            } else {
                out.append(c);
            }
        }
        out.append('"');
    }
}
