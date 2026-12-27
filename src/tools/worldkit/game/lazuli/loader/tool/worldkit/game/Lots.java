package lazuli.loader.tool.worldkit.game;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lazuli.loader.tool.worldkit.Json;
import lazuli.loader.tool.worldkit.Node;

/**
 * The lot metadata file ({@code lots.json}): the centre and spawn, the districts, and per lot its
 * name, kind, archive or group, world bounds, the street it faces, the walking path from the hub to
 * each station's post (hub, avenue, street), its stations, entities and dropped items on show
 * ({@code displays}: x, y, z, item id, damage), what the builder counted
 * ({@code facts}, including a fixture's expectations), and up to 50 failed edits.
 */
final class Lots {
    private Lots() {
    }

    static Map<String, Object> document(Node layout, List<Lot> lots, List<Map<String, Object>> districts, int[] center,
            int avenue) {
        Map<String, Object> doc = new LinkedHashMap<>();
        doc.put("format", "worldkit-lots 1");
        doc.put("name", layout.str("name", "city"));
        doc.put("center", center);
        doc.put("spawn", center);
        doc.put("floor", center[1] - 1);
        doc.put("avenue_half_width", avenue);
        doc.put("districts", districts);
        List<Object> out = new ArrayList<>();
        int stations = 0;
        int failures = 0;
        for (Lot lot : lots) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("name", lot.name);
            m.put("kind", lot.kind);
            m.put("mod", lot.mod);
            m.put("title", lot.title);
            m.put("bounds", lot.bounds(8));
            m.put("street_z", lot.streetZ);
            m.put("dir", lot.dir);
            m.put("front", new int[] {lot.x(0), lot.y(1), lot.z(0)});
            for (Map<String, Object> s : lot.stations) {
                int[] post = (int[]) s.get("post");
                List<Object> path = new ArrayList<>();
                path.add(new int[] {center[0], center[2]});
                path.add(new int[] {center[0], lot.streetZ});
                path.add(new int[] {post[0], lot.streetZ});
                path.add(new int[] {post[0], post[2]});
                s.put("path", path);
            }
            m.put("stations", lot.stations);
            m.put("entities", lot.entities);
            m.put("displays", lot.displays);
            m.put("stand_ins", lot.standIns);
            m.put("facts", lot.facts);
            m.put("failures", lot.failures.subList(0, Math.min(50, lot.failures.size())));
            m.put("failure_count", lot.failures.size());
            stations += lot.stations.size();
            failures += lot.failures.size();
            out.add(m);
        }
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("lots", lots.size());
        summary.put("stations", stations);
        summary.put("lot_failures", failures);
        doc.put("summary", summary);
        doc.put("lots", out);
        return doc;
    }

    /** The document with one lot per line, so diffs between builds stay readable. */
    static String pretty(Map<String, Object> doc) {
        StringBuilder out = new StringBuilder("{\n");
        String sep = "";
        for (Map.Entry<String, Object> e : doc.entrySet()) {
            out.append(sep).append("  ").append(Json.write(e.getKey())).append(": ");
            if (e.getValue() instanceof List && e.getKey().equals("lots")) {
                out.append("[\n");
                String inner = "";
                for (Object lot : (List<?>) e.getValue()) {
                    out.append(inner).append("    ").append(Json.write(lot));
                    inner = ",\n";
                }
                out.append("\n  ]");
            } else {
                out.append(Json.write(e.getValue()));
            }
            sep = ",\n";
        }
        return out.append("\n}\n").toString();
    }
}
