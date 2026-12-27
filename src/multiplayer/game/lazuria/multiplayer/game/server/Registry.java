package lazuria.multiplayer.game.server;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import lazuria.hooks.b173.Access;
import net.minecraft.block.Block;
import net.minecraft.item.Item;

/**
 * The id tables a guest must share with its host: blocks, items, entities and block entities, one
 * line per entry, by runtime class name, then the resolver's plan lines when it is not the identity. A guest compares the host's table with its own at login
 * and leaves, naming the first differences, when they differ: the original protocol carries only
 * numbers, so a different table would silently show other blocks.
 */
public final class Registry {
    /** Fired with the game's class loader; a listener's result is its registry's lines. */
    static final String ID_LINES = "hosting.id-lines";
    /** Fired on a guest with the host's tables, the game's class loader and the connection; a listener's result is an error. */
    public static final String HOST_IDS = "hosting.host-ids";

    private Registry() {
    }

    public static String snapshot() {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < Block.BY_ID.length; i++) {
            if (Block.BY_ID[i] != null) {
                out.append("block ").append(i).append(' ').append(Block.BY_ID[i].getClass().getName()).append('\n');
            }
        }
        for (int i = 0; i < Item.BY_ID.length; i++) {
            if (Item.BY_ID[i] != null) {
                out.append("item ").append(i).append(' ').append(Item.BY_ID[i].getClass().getName()).append('\n');
            }
        }
        table(out, "entity", (Map<?, ?>) Access.entities_by_id(null));
        table(out, "entity-key", (Map<?, ?>) Access.entities_by_key(null));
        table(out, "block-entity", (Map<?, ?>) Access.block_entities_by_type(null));
        // the resolver's plan when several ecosystems share the game (docs/resolver/README.md)
        out.append(System.getProperty("lazuria.resolve.agreement", ""));
        // the numbering of another registry the game's tables follow (StationAPI's), when an adapter keeps one
        Object lines = lazuria.core.Hooks.fire(ID_LINES, Registry.class.getClassLoader()).result();
        out.append(lines instanceof String ? (String) lines : "");
        return out.toString();
    }

    /** Keys and values as text, sorted by the key's text; class values by name. */
    private static void table(StringBuilder out, String kind, Map<?, ?> map) {
        Map<String, String> sorted = new TreeMap<>();
        for (Map.Entry<?, ?> e : map.entrySet()) {
            sorted.put(text(e.getKey()), text(e.getValue()));
        }
        for (Map.Entry<String, String> e : sorted.entrySet()) {
            out.append(kind).append(' ').append(e.getKey()).append(' ').append(e.getValue()).append('\n');
        }
    }

    private static String text(Object value) {
        return value instanceof Class ? ((Class<?>) value).getName() : String.valueOf(value);
    }

    /** The first lines that differ, or an empty list. */
    public static List<String> differences(String host, String guest, int limit) {
        TreeMap<String, Boolean> lines = new TreeMap<>();
        for (String line : host.split("\n")) {
            lines.put(line, Boolean.TRUE);
        }
        List<String> out = new ArrayList<>();
        java.util.Set<String> mine = new java.util.HashSet<>(java.util.Arrays.asList(guest.split("\n")));
        for (String line : lines.keySet()) {
            if (!mine.remove(line) && out.size() < limit) {
                out.add("host only: " + line);
            }
        }
        for (String line : new java.util.TreeSet<>(mine)) {
            if (out.size() < limit) {
                out.add("guest only: " + line);
            }
        }
        return out;
    }
}
