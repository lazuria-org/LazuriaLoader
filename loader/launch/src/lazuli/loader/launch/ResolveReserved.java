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
    /**
     * The system property, per kind, holding the numbers a mod's own file claims (not the last launch's record): a
     * 1.2.5 mod's own search for a free block reads them as taken, and its own earlier numbers, which only the record
     * holds, as free (loader/docs/RESOLVER.md, "Ids", rule {@code ids.era125-search}).
     */
    static final String CLAIMED = "lazuli.loader.resolve.claimed.";

    private ResolveReserved() {
    }

    /**
     * 1.2.5's music discs Beta lacks (chirp to 11, the items after Beta's last, cat): the 1.2.5 bridge builds them at
     * these numbers when a 1.2.5 mod reads them, and StationAPI numbers its own items from right there.
     */
    static final int ERA125_DISCS_FROM = 2258;
    static final int ERA125_DISCS_TO = 2266;

    /**
     * Entries {@code kind, ranges, classic, reserved} for blocks and items; empty without claims ({@code claims} may
     * be null). With {@code era125} (StationAPI and the 1.2.5 bridge both installed) 1.2.5's discs are reserved too.
     */
    static List<String[]> entries(ResolveClaims claims, boolean era125) {
        return entries(claims, true, era125);
    }

    /** The numbers a file claims, the last launch's record left out, as kind to ranges. */
    static java.util.Map<String, String> claimed(ResolveClaims claims) {
        java.util.Map<String, String> out = new java.util.TreeMap<>();
        for (String[] e : entries(claims, false, false)) {
            out.put(e[0], e[1]);
        }
        return out;
    }

    private static List<String[]> entries(ResolveClaims claims, boolean record, boolean era125) {
        List<String[]> out = new ArrayList<>();
        TreeSet<Integer> blocks = new TreeSet<>();
        TreeSet<Integer> items = new TreeSet<>();
        for (int disc = ERA125_DISCS_FROM; era125 && disc <= ERA125_DISCS_TO; disc++) {
            items.add(disc);
        }
        for (ResolveClaims.Claim c : claims == null ? new ArrayList<ResolveClaims.Claim>() : claims.claims) {
            if (!record && c.source.equals(ResolveClaims.RECORD_SOURCE)) {
                continue;
            }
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
