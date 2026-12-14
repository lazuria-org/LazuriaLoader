package lazuli.loader.launch;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The classic ids a plan reserves before StationAPI numbers its content (loader/docs/RESOLVER.md, "Ids"). ID
 * Resolver, the classic id manager, keeps the number it gave each classic block and item in
 * {@code config/IDResolverknownIDs.properties} ({@code BlockID.<name>|<mod>|<asked>=<given>}; an item's given
 * number is the game's index, its config id plus 256). Those numbers, above 255 too, are the classic mods' on the next
 * start and in the worlds saved with them; the plan lists them as {@code reserved} and StationAPI numbers its
 * identifiers around them. Without that file nothing is reserved.
 */
final class ResolveReserved {
    /** The system property, per kind, holding the reserved numbers as ranges ({@code 1-3 7}). */
    static final String PROPERTY = "lazuli.loader.resolve.reserved.";
    static final String CONFIG = "config/IDResolverknownIDs.properties";
    private static final Pattern LINE = Pattern.compile("(BlockID|ItemID)\\.[^|]*\\|[^|]*\\|\\d+=(\\d+)");

    private ResolveReserved() {
    }

    /** Entries {@code kind, ranges, classic, reserved} for blocks and items; empty without the file. */
    static List<String[]> entries(Path gameDir) throws IOException {
        List<String[]> out = new ArrayList<>();
        Path file = gameDir.resolve(CONFIG);
        if (!Files.isRegularFile(file)) {
            return out;
        }
        TreeSet<Integer> blocks = new TreeSet<>();
        TreeSet<Integer> items = new TreeSet<>();
        for (String line : Files.readAllLines(file, StandardCharsets.ISO_8859_1)) {
            Matcher m = LINE.matcher(line.trim());
            if (!m.matches()) {
                continue;
            }
            int given = Integer.parseInt(m.group(2));
            if (m.group(1).equals("BlockID")) {
                blocks.add(given);
                items.add(given); // a block's item has the block's number
            } else {
                items.add(given); // ID Resolver gives an item's number as the game indexes it
            }
        }
        if (!blocks.isEmpty()) {
            out.add(new String[] {"block", ranges(blocks), "classic", "reserved"});
        }
        if (!items.isEmpty()) {
            out.add(new String[] {"item", ranges(items), "classic", "reserved"});
        }
        return out;
    }

    /** Sorted numbers as ranges: {@code 1-3 7}. */
    static String ranges(TreeSet<Integer> numbers) {
        StringBuilder out = new StringBuilder();
        Integer start = null;
        Integer last = null;
        for (int n : numbers) {
            if (last != null && n == last + 1) {
                last = n;
                continue;
            }
            append(out, start, last);
            start = n;
            last = n;
        }
        append(out, start, last);
        return out.toString();
    }

    private static void append(StringBuilder out, Integer start, Integer last) {
        if (start == null) {
            return;
        }
        out.append(out.length() == 0 ? "" : " ").append(start);
        if (!start.equals(last)) {
            out.append('-').append(last);
        }
    }
}
