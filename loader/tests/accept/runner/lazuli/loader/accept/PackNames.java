package lazuli.loader.accept;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;

/**
 * The names a whole pack gives Beta's own blocks and items, read back as the original's: each trace's {@code .ids}
 * names the number behind each name it wrote, and a number both games name alike is the same block or item, so a
 * pack mod's new name for it (Split Woods calls Beta's log {@code tile.splitwoods.oak_log}) compares as the original's
 * ({@code tile.log}). A number the bridge moved is named by the 1.2.5 mod alike in both games and needs none.
 */
final class PackNames {
    private final Map<String, String> original = new TreeMap<>();

    /** The bridge's names that differ from the original's for the same number, to the original's. */
    PackNames(Path originalIds, Path bridgeIds) throws IOException {
        Map<String, String> before = read(originalIds);
        for (Map.Entry<String, String> name : read(bridgeIds).entrySet()) {
            String was = before.get(name.getKey());
            if (was != null && !was.equals(name.getValue()) && !name.getValue().isEmpty()) {
                original.put(name.getValue(), was);
            }
        }
    }

    /** A bridge fact's value with each renamed block or item named as in the original. */
    String asOriginal(String value) {
        if (value == null || original.isEmpty()) {
            return value;
        }
        String out = value;
        for (Map.Entry<String, String> name : original.entrySet()) {
            out = out.replace("\"" + name.getKey() + "\"", "\"" + name.getValue() + "\"")
                    .replace("=" + name.getKey() + ":", "=" + name.getValue() + ":");
            if (out.startsWith(name.getKey() + ":")) {
                out = name.getValue() + out.substring(name.getKey().length());
            }
        }
        return out;
    }

    /** {@code <kind> <number>} to its name, from a trace's {@code .ids}; none when the trace wrote none. */
    private static Map<String, String> read(Path ids) throws IOException {
        Map<String, String> out = new TreeMap<>();
        if (!Files.exists(ids)) {
            return out;
        }
        for (String line : Files.readAllLines(ids, StandardCharsets.UTF_8)) {
            int name = line.indexOf(' ', line.indexOf(' ') + 1);
            if (name > 0) {
                out.put(line.substring(0, name), line.substring(name + 1));
            }
        }
        return out;
    }
}
