package lazuria.core.config;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lazuria.api.LoaderException;

/**
 * The TOML subset {@code playtest.toml} reads: {@code [table]} headers, {@code key = value} with a
 * string ({@code "..."} or {@code '...'}), an integer, {@code true}/{@code false} or an array of
 * one of those, and {@code #} comments. A key with other signs is in double quotes. Floats, dates, inline tables and dotted keys fail with the
 * file and line.
 */
public final class TomlFile {
    /** One value: its text form (arrays joined by commas), its type and where it was written. */
    public static final class Entry {
        public final String key;
        public final String value;
        public final String type;
        public final int line;

        Entry(String key, String value, String type, int line) {
            this.key = key;
            this.value = value;
            this.type = type;
            this.line = line;
        }
    }

    private final String file;
    private final Map<String, Entry> entries = new LinkedHashMap<>();

    private TomlFile(String file) {
        this.file = file;
    }

    /** Every {@code table.key} in file order. */
    public Map<String, Entry> entries() {
        return entries;
    }

    public static TomlFile parse(String file, String text) {
        TomlFile toml = new TomlFile(file);
        String table = "";
        String[] lines = lazuria.launch.inputs.SettingsText.unmarked(text).split("\n", -1);
        for (int i = 0; i < lines.length; i++) {
            String line = stripComment(lines[i]).trim();
            int number = i + 1;
            if (line.isEmpty()) {
                continue;
            }
            if (line.startsWith("[")) {
                if (!line.endsWith("]") || line.startsWith("[[")) {
                    throw toml.error(number, "a table header is [name]");
                }
                table = line.substring(1, line.length() - 1).trim();
                // a dotted name is a table inside another: the resolver's [mods.prefer]
                if (!table.matches("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)*")) {
                    throw toml.error(number, "table names are letters, digits and underscores, dotted: [" + table + "]");
                }
                continue;
            }
            boolean quoted = line.startsWith("\"") && line.indexOf('"', 1) > 1; // a file's name, in [mods.over]
            int eq = line.indexOf('=', quoted ? line.indexOf('"', 1) : 0);
            if (eq <= 0) {
                throw toml.error(number, "expected key = value");
            }
            String key = line.substring(0, eq).trim();
            if (quoted && key.indexOf('"', 1) == key.length() - 1) {
                key = key.substring(1, key.length() - 1);
            } else if (!key.matches("[A-Za-z0-9_-]+")) {
                throw toml.error(number, "keys are letters, digits, '_' and '-' (no dotted keys): " + key);
            }
            String full = table.isEmpty() ? key : table + "." + key;
            if (toml.entries.containsKey(full)) {
                throw toml.error(number, full + " is set twice (first on line " + toml.entries.get(full).line + ")");
            }
            toml.entries.put(full, toml.value(full, line.substring(eq + 1).trim(), number));
        }
        return toml;
    }

    private Entry value(String key, String raw, int line) {
        if (raw.startsWith("[")) {
            if (!raw.endsWith("]")) {
                throw error(line, "arrays close on the same line");
            }
            List<String> items = new ArrayList<>();
            String type = null;
            for (String part : splitArray(raw.substring(1, raw.length() - 1), line)) {
                Entry item = value(key, part, line);
                if (type != null && !type.equals(item.type)) {
                    throw error(line, "an array holds values of one type");
                }
                type = item.type;
                items.add(item.value);
            }
            return new Entry(key, String.join(",", items), "array of " + (type == null ? "string" : type), line);
        }
        if (raw.length() >= 2 && (raw.startsWith("\"") && raw.endsWith("\"") || raw.startsWith("'") && raw.endsWith("'"))) {
            String body = raw.substring(1, raw.length() - 1);
            return new Entry(key, raw.startsWith("\"") ? unescape(body, line) : body, "string", line);
        }
        if (raw.equals("true") || raw.equals("false")) {
            return new Entry(key, raw, "boolean", line);
        }
        if (raw.matches("[+-]?[0-9]+")) {
            return new Entry(key, raw.startsWith("+") ? raw.substring(1) : raw, "integer", line);
        }
        throw error(line, "unsupported value " + raw + " (strings, integers, booleans and arrays of them)");
    }

    private List<String> splitArray(String body, int line) {
        List<String> out = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        char quote = 0;
        for (char c : body.toCharArray()) {
            if (quote != 0) {
                quote = c == quote ? 0 : quote;
            } else if (c == '"' || c == '\'') {
                quote = c;
            } else if (c == ',') {
                out.add(current.toString().trim());
                current.setLength(0);
                continue;
            }
            current.append(c);
        }
        if (quote != 0) {
            throw error(line, "unclosed string in array");
        }
        if (!current.toString().trim().isEmpty()) {
            out.add(current.toString().trim());
        }
        return out;
    }

    private String unescape(String body, int line) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < body.length(); i++) {
            char c = body.charAt(i);
            if (c != '\\') {
                out.append(c);
                continue;
            }
            char next = ++i < body.length() ? body.charAt(i) : ' ';
            int at = "\\\"ntr".indexOf(next);
            if (at < 0) {
                throw error(line, "unsupported escape \\" + next);
            }
            out.append("\\\"\n\t\r".charAt(at));
        }
        return out.toString();
    }

    private static String stripComment(String line) {
        char quote = 0;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (quote != 0) {
                quote = c == quote && line.charAt(i - 1) != '\\' ? 0 : quote;
            } else if (c == '"' || c == '\'') {
                quote = c;
            } else if (c == '#') {
                return line.substring(0, i);
            }
        }
        return line;
    }

    LoaderException error(int line, String message) {
        return new LoaderException("config.toml", file + ":" + line + ": " + message);
    }
}
