package lazuli.loader.tool.worldkit.game;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lazuli.loader.tool.worldkit.Json;
import lazuli.loader.tool.worldkit.Node;

/**
 * Curated fixtures from data files. A fixture names its size ({@code [width, depth]}) and a list of
 * {@code ops} in lot coordinates ({@code [u, y, v]}, {@code y = 1} on the floor):
 * {@code set} (at, block, meta, quiet), {@code fill} and {@code outline} (from, to, block, meta),
 * {@code use} (at, item, damage, yaw: placed as the player's item use places it), {@code put}
 * (at, slot, item, damage, count), {@code entity} (at, key, yaw), {@code sign} (at, lines) and
 * {@code fire} (at: lights a portal frame). Its {@code stations}, {@code expect}, {@code boundary}
 * and other keys pass through to the lot metadata with positions in world coordinates.
 */
final class Fixtures {
    private final Site site;
    private final Refs refs;

    Fixtures(Site site, Refs refs) {
        this.site = site;
        this.refs = refs;
    }

    static Lot lot(Node fixture, String kind) {
        int[] size = fixture.ints("size");
        return new Lot(fixture.str("name", "fixture"), kind, fixture.str("group", "-"), size[0], size[1]);
    }

    void build(Lot lot, Node fixture) {
        site.sign(lot.x(-1), lot.y(1), lot.z(-1), lot.signToStreet(), Museum.split(lot.name));
        int ok = 0;
        int failed = 0;
        for (Node op : fixture.list("ops")) {
            if (run(lot, op)) {
                ok++;
            } else {
                failed++;
                lot.failures.add("op " + Json.write(op.raw()));
            }
        }
        for (int u = -1; u <= lot.width; u++) {
            for (int v = -1; v <= lot.depth; v++) {
                for (int y = 0; y <= 8; y++) {
                    if (!site.blockEntitySaves(lot.x(u), lot.y(y), lot.z(v), "fixture")) {
                        failed++;
                    }
                }
            }
        }
        lot.facts.put("ops_ok", ok);
        lot.facts.put("ops_failed", failed);
        for (Node s : fixture.list("stations")) {
            int[] at = s.ints("at");
            int block = site.world.getBlock(lot.x(at[0]), lot.y(at[1]), lot.z(at[2]));
            Map<String, Object> station = lot.station(at[0], at[1], at[2], block,
                    site.world.getBlockMetadata(lot.x(at[0]), lot.y(at[1]), lot.z(at[2])), s.str("role", "operate"));
            for (String key : s.keys()) {
                if (!key.equals("at") && !key.equals("role")) {
                    station.put(key, resolved(key, s.get(key)));
                }
            }
            int[] post = s.ints("post");
            if (post != null) {
                station.put("post", new int[] {lot.x(post[0]), lot.y(post[1]), lot.z(post[2])});
            }
        }
        for (String key : fixture.keys()) {
            int[] box = key.equals("boundary") ? fixture.ints(key) : null;
            if (box != null && box.length == 6) {
                lot.facts.put(key, new int[] {lot.x(Math.min(box[0], box[3])), lot.y(Math.min(box[1], box[4])),
                    Math.min(lot.z(box[2]), lot.z(box[5])), lot.x(Math.max(box[0], box[3])), lot.y(Math.max(box[1], box[4])),
                    Math.max(lot.z(box[2]), lot.z(box[5]))});
            } else if (!key.equals("ops") && !key.equals("stations") && !key.equals("size") && !key.equals("name")) {
                lot.facts.put(key, world(lot, fixture.get(key).raw()));
            }
        }
    }

    private boolean run(Lot lot, Node op) {
        int[] at = op.ints("at");
        int[] from = op.ints("from");
        int[] to = op.ints("to");
        switch (op.str("op", "")) {
            case "set":
                int id = refs.block(op.str("block", null));
                return id >= 0 && site.set(lot.x(at[0]), lot.y(at[1]), lot.z(at[2]), id, op.num("meta", 0),
                        op.flag("quiet", false), "set " + op.str("block", ""));
            case "fill":
            case "outline":
                int fid = refs.block(op.str("block", null));
                if (fid < 0) {
                    return false;
                }
                for (int u = Math.min(from[0], to[0]); u <= Math.max(from[0], to[0]); u++) {
                    for (int v = Math.min(from[2], to[2]); v <= Math.max(from[2], to[2]); v++) {
                        boolean edge = u == from[0] || u == to[0] || v == from[2] || v == to[2];
                        for (int y = Math.min(from[1], to[1]); y <= Math.max(from[1], to[1]); y++) {
                            if (edge || op.str("op", "").equals("fill")) {
                                site.set(lot.x(u), lot.y(y), lot.z(v), fid, op.num("meta", 0), op.flag("quiet", false),
                                        "fill");
                            }
                        }
                    }
                }
                return true;
            case "use":
                return site.use(lot.x(at[0]), lot.y(at[1]), lot.z(at[2]), refs.item(op.str("item", null)),
                        op.num("damage", 0), lot.yaw(op.num("yaw", 0)), "use " + op.str("item", ""));
            case "put":
                return site.put(lot.x(at[0]), lot.y(at[1]), lot.z(at[2]), op.num("slot", 0),
                        refs.item(op.str("item", null)), op.num("damage", 0), op.num("count", 1)) > 0;
            case "entity":
                String key = refs.entity(op.str("key", ""));
                String status = key == null ? "unknown-entity" : site.spawn(key, lot.x(at[0]) + 0.5, lot.y(at[1]),
                        lot.z(at[2]) + 0.5, lot.yaw(op.num("yaw", 0)), 0);
                Map<String, Object> e = new LinkedHashMap<>();
                e.put("key", op.str("key", ""));
                e.put("pos", new int[] {lot.x(at[0]), lot.y(at[1]), lot.z(at[2])});
                e.put("status", status);
                lot.entities.add(e);
                return status.equals("spawned");
            case "sign":
                List<String> lines = new ArrayList<>();
                for (Node l : op.list("lines")) {
                    lines.add(l.text());
                }
                site.sign(lot.x(at[0]), lot.y(at[1]), lot.z(at[2]), lot.signToStreet(), lines.toArray(new String[0]));
                return true;
            case "fire":
                return site.set(lot.x(at[0]), lot.y(at[1]), lot.z(at[2]), 51, 0, false, "fire");
            default:
                return false;
        }
    }

    /** Item and block references in a station become ids. */
    private Object resolved(String key, Node value) {
        if ((key.equals("item") || key.equals("block")) && value.raw() instanceof String) {
            return key.equals("item") ? refs.item(value.text()) : refs.block(value.text());
        }
        return value.raw();
    }

    /** Positions ({@code at}, {@code from}, {@code to}, {@code boundary}) in world coordinates; item refs as ids. */
    private Object world(Lot lot, Object value) {
        if (value instanceof Map) {
            Map<String, Object> out = new LinkedHashMap<>();
            for (Map.Entry<?, ?> e : ((Map<?, ?>) value).entrySet()) {
                String key = String.valueOf(e.getKey());
                Node n = new Node(e.getValue());
                if ((key.equals("at") || key.equals("from") || key.equals("to")) && n.list(null).size() == 3) {
                    int[] p = n.ints(null);
                    out.put(key, new int[] {lot.x(p[0]), lot.y(p[1]), lot.z(p[2])});
                } else if (key.equals("item") && e.getValue() instanceof String) {
                    out.put(key, refs.item((String) e.getValue()));
                } else {
                    out.put(key, world(lot, e.getValue()));
                }
            }
            return out;
        } else if (value instanceof List) {
            List<Object> out = new ArrayList<>();
            for (Object o : (List<?>) value) {
                out.add(world(lot, o));
            }
            return out;
        }
        return value;
    }
}
