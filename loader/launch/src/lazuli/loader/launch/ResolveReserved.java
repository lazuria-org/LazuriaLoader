package lazuli.loader.launch;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

/**
 * The classic ids a plan reserves before StationAPI numbers its content (loader/docs/RESOLVER.md, "Classic id
 * sources"): each number a classic mod claims ({@link ResolveClaims}), above 255 too, as {@code reserved} ranges;
 * StationAPI numbers its identifiers around them. A block's item has the block's number, so a block's number is
 * reserved among the items too. Without claims nothing is reserved.
 */
final class ResolveReserved {
    /** The system property, per kind, holding the reserved numbers as ranges ({@code 1-3 7}). */
    static final String PROPERTY = "lazuli.loader.resolve.reserved.";

    private ResolveReserved() {
    }

    /** Entries {@code kind, ranges, classic, reserved} for blocks and items; empty without claims. */
    static List<String[]> entries(ResolveClaims claims) {
        List<String[]> out = new ArrayList<>();
        TreeSet<Integer> blocks = new TreeSet<>();
        TreeSet<Integer> items = new TreeSet<>();
        for (ResolveClaims.Claim c : claims.claims) {
            if (c.kind.equals("block")) {
                blocks.add(c.number);
                items.add(c.number);
            } else if (c.kind.equals("item")) {
                items.add(c.number);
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
