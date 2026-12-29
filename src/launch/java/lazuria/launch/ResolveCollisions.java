package lazuria.launch;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Numbers two classic mods claim (docs/resolver/ids.md, "Classic id sources"). Each is a named finding: a
 * conflict ({@code ids.claim}) when a documented rule settles it, else a refusal ({@code ids.classic-collision})
 * that stops the launch. The rules: a classic mod replacing a game block or item takes its number, so several
 * replacing one game number leave it to the last to load; ID Resolver, when installed, gives each ask its own
 * number; a classic number StationAPI held at the last launch is reserved now, so StationAPI numbers around it.
 */
final class ResolveCollisions {
    static final String CONFLICT = "ids.claim";
    static final String REFUSAL = "ids.classic-collision";

    private ResolveCollisions() {
    }

    /** In a classic game an old config alone is no evidence that its mod still loads. */
    static void classicAlone(java.nio.file.Path game, Resolve plan) throws java.io.IOException {
        java.util.Set<String> installed = new java.util.HashSet<>();
        for (String path : plan.ecosystems.get("classic")) {
            for (String entry : ResolveModFiles.entries(game.resolve(path))) {
                if (entry.startsWith("mod_") && entry.endsWith(".class") && entry.indexOf('/') < 0 && entry.indexOf('$') < 0) {
                    installed.add(ResolveClaims.mod(entry.substring(0, entry.length() - 6)));
                }
            }
        }
        if (installed.size() > 1) {
            ResolveClaims claims = ResolveClaims.read(game, false, plan.ecosystems);
            claims.recordedConflicts.clear();
            claims.claims.removeIf(c -> !installed.contains(ResolveClaims.mod(c.owner)));
            find(claims, false, plan.conflicts, plan.refusals);
        }
    }

    /** Adds the findings of the claims to the plan's conflicts and refusals. */
    static void find(ResolveClaims claims, boolean idResolver, List<String[]> conflicts, List<String[]> refusals) {
        Map<String, List<ResolveClaims.Claim>> byNumber = new TreeMap<>();
        for (ResolveClaims.Claim c : claims.claims) {
            boolean counted = c.source.equals(ResolveClaims.CONFIG_SOURCE)
                    || idResolver && c.source.equals(ResolveClaims.ID_RESOLVER_SOURCE);
            if (!counted) {
                continue;
            }
            add(byNumber, c.kind + " " + c.number, c);
            if (c.kind.equals("block") && c.number >= 256) {
                add(byNumber, "item " + c.number, c); // the block's item, in the items' range
            }
        }
        for (Map.Entry<String, List<ResolveClaims.Claim>> e : byNumber.entrySet()) {
            List<String> owners = mods(e.getValue());
            if (owners.size() < 2) {
                continue;
            }
            String claimants = String.join(" ", owners);
            if (game(e.getKey())) {
                conflicts.add(new String[] {CONFLICT, e.getKey(), claimants, "several classic mods replace one game "
                        + e.getKey().split(" ")[0], "a classic mod replacing a game entry takes its number: the last to load"});
            } else if (idResolver && givenOnce(e.getValue())) {
                conflicts.add(new String[] {CONFLICT, e.getKey(), claimants, "several classic mods ask for one number",
                        "ID Resolver gives each ask its own number as the mods register"});
            } else {
                refusals.add(new String[] {REFUSAL, e.getKey(), "claimed by " + claimants});
            }
        }
        for (String[] r : claims.recordedConflicts) {
            String subject = r[0] + " " + r[1];
            if (r[2].startsWith("modloader:")) {
                refusals.add(new String[] {REFUSAL, subject, "two classic mods registered it at the last launch"
                        + " (" + ResolveClaims.RECORD_FILE + ": delete it once one of them moves)"});
            } else {
                conflicts.add(new String[] {CONFLICT, subject, "classic stationapi", "a classic mod asked at the last launch for"
                        + " the number " + r[2] + " held", "reserved: StationAPI numbers around it"});
            }
        }
    }

    /** Throws naming each refused id, so the launch stops before any game class loads. */
    static void refuse(List<String[]> refusals) {
        List<String> named = new ArrayList<>();
        for (String[] r : refusals) {
            String fix = REFUSAL.equals(r[0]) ? ". Back up the world and give the mods separate numbers in their settings." : "";
            named.add(r[0] + " " + r[1] + ": " + r[2] + fix);
        }
        if (!named.isEmpty()) {
            throw new IllegalStateException(String.join("; ", named) + " (" + Resolve.REPORT + ")");
        }
    }

    private static void add(Map<String, List<ResolveClaims.Claim>> byNumber, String key, ResolveClaims.Claim c) {
        byNumber.computeIfAbsent(key, k -> new ArrayList<>()).add(c);
    }

    /** The claims' owners, one per mod: a config file and its mod's class ({@code IC2.cfg}, mod_IC2) are one. */
    private static List<String> mods(List<ResolveClaims.Claim> claims) {
        List<String> owners = new ArrayList<>();
        List<String> seen = new ArrayList<>();
        for (ResolveClaims.Claim c : claims) {
            String mod = ResolveClaims.mod(c.owner);
            boolean same = false;
            for (String other : seen) {
                same |= ResolveClaims.sameMod(mod, other);
            }
            if (!same) {
                seen.add(mod);
                owners.add(c.owner);
            }
        }
        return owners;
    }

    /** Whether ID Resolver gave the number to at most one of the claims: two of its own would be its own error. */
    private static boolean givenOnce(List<ResolveClaims.Claim> claims) {
        int given = 0;
        for (ResolveClaims.Claim c : claims) {
            given += c.source.equals(ResolveClaims.ID_RESOLVER_SOURCE) ? 1 : 0;
        }
        return given <= 1;
    }

    /** Whether a {@code kind number} is one of the game's: blocks 1-96, items 256-359 and the records 2256-2257. */
    static boolean game(String key) {
        String[] f = key.split(" ");
        int n = Integer.parseInt(f[1]);
        return f[0].equals("block") ? n >= 1 && n <= 96 : n >= 256 && n <= 359 || n == 2256 || n == 2257;
    }
}
