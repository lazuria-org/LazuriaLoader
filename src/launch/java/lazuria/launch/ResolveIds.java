package lazuria.launch;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * The resolver's id table before launch (docs/resolver/ids.md, "Ids"): which numbers each ecosystem's
 * blocks, items and entities take. Classic and 1.2.5 mods ask for their own numbers, from their code or their
 * config files, inside the game's ranges; StationAPI numbers its mods' content itself, by name, as the game
 * starts. The plan gives StationAPI's blocks the numbers above the game's byte, where no classic or 1.2.5 block
 * can be, and leaves the shared item and entity ranges to the record taken at registration
 * ({@code resolver-ids.txt}), which names any number two owners claim.
 */
final class ResolveIds {
    /** Where the launch tells the game to write the record of the numbers given at registration. */
    static final String RECORD = "lazuria.resolve.ids";
    static final String RECORD_FILE = "resolver-ids.txt";
    /** The record of the launch before, from a start until that start writes its own. */
    private static final String LAST_RECORD_FILE = "resolver-ids.last.txt";
    /** The settings the plan gives the wide-ids adapter when StationAPI's blocks share the game. */
    static final String WIDE = "ids.extend on, ids.extend.storage loader";

    private ResolveIds() {
    }

    /** Entries {@code kind, id, owner, status}; empty for the identity plan. */
    static List<String[]> plan(Set<String> ecosystems) {
        List<String[]> out = new ArrayList<>();
        if (ecosystems.size() <= 1) {
            return out;
        }
        List<String> asking = new ArrayList<>();
        for (String ecosystem : new String[] {"classic", "bridge-1.2.5"}) {
            if (ecosystems.contains(ecosystem)) {
                asking.add(ecosystem);
            }
        }
        String own = String.join(" ", asking);
        if (!asking.isEmpty()) {
            out.add(new String[] {"block", "1-255", own, "asked"});
        }
        if (ecosystems.contains("stationapi")) {
            out.add(new String[] {"block", "256-", "stationapi", "planned"});
        }
        List<String> items = new ArrayList<>(asking);
        if (ecosystems.contains("stationapi")) {
            items.add("stationapi");
        }
        out.add(new String[] {"item", "256-31999", String.join(" ", items), "recorded"});
        if (!asking.isEmpty()) {
            out.add(new String[] {"entity", "1-255", own, "recorded"});
        }
        return out;
    }

    /** The game's chunk under official names: a jar-mod that replaces it gives blocks numbers above 255. */
    private static final String CHUNK = "lm";

    /**
     * A block packet has one byte for a block's number. Whether this game's blocks may have more: StationAPI numbers
     * its own from 256, the 1.2.5 bridge from 4095 down, and a pack's jar-mods widen the game's chunk. A guest without
     * the high bytes saw another block, or one that is none, and its game ended.
     */
    static boolean wide(Set<String> ecosystems, Set<String> replaced, boolean server) {
        return ecosystems.contains("stationapi") || !server && (ecosystems.contains("bridge-1.2.5") || replaced.contains(CHUNK));
    }

    /**
     * StationAPI alone keeps its numbering, so there may be no planned ranges. A block packet still needs
     * its high bytes. Supply defaults below the player's own settings, on the host and on the guest.
     */
    static void carry(Resolve plan, boolean server) {
        boolean station = plan.ecosystems.containsKey("stationapi");
        fallback("ids.extend", wide(plan.ecosystems.keySet(), plan.classOwners.keySet(), server) ? "on" : null);
        fallback("ids.extend.storage", station ? "loader" : null);
        for (String[] e : plan.ids) {
            if (e[3].equals("reserved")) {
                System.setProperty(ResolveReserved.PROPERTY + e[0], e[1]);
            }
        }
    }

    private static void fallback(String key, String value) {
        if (value == null) {
            System.clearProperty(Resolve.DEFAULT + key);
        } else {
            System.setProperty(Resolve.DEFAULT + key, value);
        }
    }

    /**
     * The plan's id lines for the host's first packet ({@link Resolve#agreement}), without the reserved numbers:
     * each machine reads them from its own files, and the id tables the host sends compare the numbers given.
     */
    static void lines(List<String[]> entries, StringBuilder lines) {
        for (String[] e : entries) {
            if (e[3].equals("reserved")) {
                continue;
            }
            lines.append("plan ids ").append(e[0]).append(' ').append(e[1]).append(' ').append(e[2]).append(": ")
                    .append(e[3]).append('\n');
        }
    }

    /** Sets the record aside for the start that writes a new one: a start that stops midway leaves the old to read. */
    static void setAside(java.nio.file.Path gameDir) throws java.io.IOException {
        java.nio.file.Path record = gameDir.resolve(RECORD_FILE);
        if (java.nio.file.Files.isRegularFile(record)) {
            java.nio.file.Files.move(record, gameDir.resolve(LAST_RECORD_FILE),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
    }

    /** The lines of the last record a start wrote whole; none before the first. */
    static java.util.List<String> lastRecord(java.nio.file.Path gameDir) throws java.io.IOException {
        for (String name : new String[] {RECORD_FILE, LAST_RECORD_FILE}) {
            java.nio.file.Path record = gameDir.resolve(name);
            if (java.nio.file.Files.isRegularFile(record)) {
                return java.nio.file.Files.readAllLines(record, java.nio.charset.StandardCharsets.UTF_8);
            }
        }
        return java.util.Collections.emptyList();
    }
}
