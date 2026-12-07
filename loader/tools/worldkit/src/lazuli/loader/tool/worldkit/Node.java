package lazuli.loader.tool.worldkit;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/** Read access to one parsed JSON value ({@link Json}), with defaults for missing keys. */
public final class Node {
    private final Object value;

    public Node(Object value) {
        this.value = value;
    }

    public static Node read(Path file) throws IOException {
        return new Node(Json.parse(new String(Files.readAllBytes(file), StandardCharsets.UTF_8)));
    }

    public Object raw() {
        return value;
    }

    public boolean has(String key) {
        return value instanceof Map && ((Map<?, ?>) value).get(key) != null;
    }

    public Node get(String key) {
        return new Node(value instanceof Map ? ((Map<?, ?>) value).get(key) : null);
    }

    public String str(String key, String fallback) {
        Object v = get(key).value;
        return v == null ? fallback : v instanceof Double ? Json.write(v) : String.valueOf(v);
    }

    public int num(String key, int fallback) {
        Object v = get(key).value;
        return v instanceof Number ? ((Number) v).intValue() : v instanceof String ? Integer.parseInt((String) v) : fallback;
    }

    public boolean flag(String key, boolean fallback) {
        Object v = get(key).value;
        return v instanceof Boolean ? (Boolean) v : fallback;
    }

    /** The elements of an array value; empty when absent. */
    public List<Node> list(String key) {
        Object v = key == null ? value : get(key).value;
        if (!(v instanceof List)) {
            return Collections.emptyList();
        }
        List<Node> out = new ArrayList<>();
        for (Object o : (List<?>) v) {
            out.add(new Node(o));
        }
        return out;
    }

    /** An array of numbers; {@code null} when absent. */
    public int[] ints(String key) {
        List<Node> list = list(key);
        if (list.isEmpty()) {
            return null;
        }
        int[] out = new int[list.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = ((Number) list.get(i).value).intValue();
        }
        return out;
    }

    /** The keys of an object value, in file order. */
    public List<String> keys() {
        List<String> out = new ArrayList<>();
        if (value instanceof Map) {
            for (Object k : ((Map<?, ?>) value).keySet()) {
                out.add(String.valueOf(k));
            }
        }
        return out;
    }

    public String text() {
        return value == null ? null : value instanceof Double ? Json.write(value) : String.valueOf(value);
    }
}
