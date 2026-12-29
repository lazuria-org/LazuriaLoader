package lazuria.launch;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Which copy of a mod installed in several ecosystems runs: no copy wins by default (docs/resolver/README.md, "The
 * same mod"). {@code [mods.prefer]} in {@code lazuria.toml} names it; else the worlds under {@code saves/} do when
 * they hold content of exactly one copy ({@link ResolveWorlds}); else, on a client that joins hosts, the copy its
 * host runs ({@link ResolveAsk}, kept in {@value #HOST_PLAN}). Otherwise the launch is refused, naming the
 * line that settles it ({@link ResolveChoices}). Each launch that starts records the copies it ran
 * ({@value #LAUNCHES}): a world saved after it holds them.
 */
final class ResolveSettle {
    /** The record of the copies each launch ran, oldest first. */
    static final String LAUNCHES = "resolver-same-mod.txt";
    /** A joining client's record of the copies its last host ran, written at login from the host's plan lines. */
    static final String HOST_PLAN = "resolver-host-plan.txt";
    /** The system property naming {@value #HOST_PLAN} for the hosting adapter. */
    public static final String HOST_PLAN_PROPERTY = "lazuria.resolve.host-plan";
    private static final int KEPT_LAUNCHES = 64;

    /** How a mod's copy was chosen: the family that runs (empty for none), by whom, and the evidence. */
    static final class Settled {
        final String family;
        final String by;
        final List<String> evidence;

        Settled(String family, String by, List<String> evidence) {
            this.family = family;
            this.by = by;
            this.evidence = evidence;
        }
    }

    /** One launch's record: its time and the family of each mod's copy it ran. */
    static final class Launch {
        final long time;
        final String when;
        final Map<String, String> copies = new TreeMap<>();

        Launch(long time) {
            this.time = time;
            this.when = java.time.Instant.ofEpochMilli(time).toString();
        }
    }

    private ResolveSettle() {
    }

    /**
     * The mod's copy, or null when the launch cannot start with it: a refusal is added for a choice that would drop
     * saved content or names a missing copy; an unsettled mod adds none (its finding names the choices).
     */
    static Settled settleCopy(String mod, TreeSet<String> families, Map<String, Map<String, TreeSet<String>>> worlds,
            ResolvePrefs prefs, Map<String, String> host, List<String[]> refusals, Map<String, Map<String, Object>> extra) {
        String chosen = prefs.prefer.get(mod);
        if (chosen != null) {
            String family = ResolveMods.family(chosen.equals("1.2.5") ? "bridge-1.2.5" : chosen);
            if (!families.contains(family)) {
                refusals.add(new String[] {"mods.prefer", mod, "[mods.prefer] names " + chosen + ", which has no copy of "
                        + mod + "; its copies are in " + String.join(" ", families)});
                List<Object> fixes = new ArrayList<>();
                families.forEach(f -> fixes.add(toml(mod, f)));
                extra.computeIfAbsent("mods.prefer " + mod, k -> Resolve.object()).put("fixes", fixes);
                return null;
            }
            List<Object> fixes = new ArrayList<>();
            worlds.forEach((world, held) -> held.forEach((other, evidence) -> {
                if (!other.equals(family)) {
                    refusals.add(new String[] {"mods.same-mod-world", mod, world + " holds " + mod + "'s " + other
                            + " copy's content (" + some(evidence) + "), which [mods.prefer] " + mod + " = \"" + chosen
                            + "\" does not load; keep that copy with " + fix(mod, other)});
                    if (!fixes.contains(toml(mod, other))) {
                        fixes.add(toml(mod, other));
                    }
                }
            }));
            if (!fixes.isEmpty()) {
                extra.computeIfAbsent("mods.same-mod-world " + mod, k -> Resolve.object()).put("fixes", fixes);
            }
            return new Settled(family, "[mods.prefer]", new ArrayList<>());
        }
        TreeSet<String> held = new TreeSet<>();
        List<String> evidence = new ArrayList<>();
        worlds.forEach((world, copies) -> copies.forEach((family, what) -> {
            held.add(family);
            evidence.add(world + ": " + family + " (" + some(what) + ")");
        }));
        if (held.size() > 1) {
            extra.computeIfAbsent("mods.same-mod-world " + mod, k -> Resolve.object()).put("fixes", new ArrayList<>());
            refusals.add(new String[] {"mods.same-mod-world", mod, "the saved worlds hold content of " + String.join(
                    " and ", held) + " copies of " + mod + ", and only one can run: " + String.join("; ", evidence)});
            return null;
        }
        if (held.size() == 1) {
            return new Settled(held.first(), "the world " + String.join(" ", worlds.keySet()), evidence);
        }
        String hosts = host.get(mod);
        if (hosts != null && families.contains(hosts)) {
            return new Settled(hosts, "the host (" + HOST_PLAN + ")", new ArrayList<>());
        }
        if (hosts != null) {
            refusals.add(new String[] {"mods.same-mod-host", mod, "the host runs " + mod + "'s " + hosts
                    + " copy, which is not installed here; its copies here are in " + String.join(" ", families)
                    + ". To play without that host, choose another server or write " + fix(mod, families.first())});
            return null;
        }
        return null;
    }

    /** The lines of {@code lazuria.toml} that keep the family's copy, as the file holds them. */
    static String toml(String mod, String family) {
        return fix(mod, family).replaceFirst("\\] ", "]\n");
    }

    /** The line of {@code lazuria.toml} that keeps the family's copy, with its table on one line. */
    static String fix(String mod, String family) {
        return "[mods.prefer] " + mod + " = \"" + (family.equals("bridge-1.2.5") ? "1.2.5" : family) + "\"";
    }

    static String some(TreeSet<String> evidence) {
        List<String> first = new ArrayList<>(evidence).subList(0, Math.min(4, evidence.size()));
        return String.join(", ", first) + (evidence.size() > first.size() ? ", ..." : "");
    }

    /** The launches the record keeps, oldest first. */
    static List<Launch> launches(Path gameDir) throws IOException {
        List<Launch> out = new ArrayList<>();
        Path file = gameDir.resolve(LAUNCHES);
        if (!Files.isRegularFile(file)) {
            return out;
        }
        for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
            String[] f = line.trim().split(" ");
            if (f.length == 2 && f[0].equals("launch") && f[1].matches("\\d+")) {
                out.add(new Launch(Long.parseLong(f[1])));
            } else if (f.length == 2 && !out.isEmpty() && !line.startsWith("#")) {
                out.get(out.size() - 1).copies.put(f[0], f[1]);
            }
        }
        return out;
    }

    /** The last launch at or before the time, else null. */
    static Launch before(List<Launch> launches, long millis) {
        Launch out = null;
        for (Launch launch : launches) {
            out = launch.time <= millis ? launch : out;
        }
        return out;
    }

    /**
     * Records this launch's copies, the family of each settled mod: when the plan settled one, or when the record
     * exists (a launch with one ecosystem then records that it ran no other copy).
     */
    static void record(Path gameDir, Map<String, String> copies) throws IOException {
        Path file = gameDir.resolve(LAUNCHES);
        if (copies.isEmpty() && !Files.isRegularFile(file)) {
            return;
        }
        List<Launch> launches = launches(gameDir);
        Launch now = new Launch(System.currentTimeMillis());
        now.copies.putAll(copies);
        launches.add(now);
        StringBuilder out = new StringBuilder("# the copy of each mod in several ecosystems each launch ran"
                + " (docs/resolver/same-mod.md, \"The same mod\")\n");
        for (Launch launch : launches.subList(Math.max(0, launches.size() - KEPT_LAUNCHES), launches.size())) {
            out.append("launch ").append(launch.time).append('\n');
            launch.copies.forEach((mod, family) -> out.append(mod).append(' ').append(family).append('\n'));
        }
        Files.write(file, out.toString().getBytes(StandardCharsets.UTF_8));
    }

    /** The copies a joining client's last host ran: {@code <mod> <family>} lines. */
    static Map<String, String> hostPlan(Path gameDir) throws IOException {
        Map<String, String> out = new TreeMap<>();
        Path file = gameDir.resolve(HOST_PLAN);
        if (Files.isRegularFile(file)) {
            for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                String[] f = line.trim().split(" ");
                if (f.length == 2 && !line.startsWith("#")) {
                    out.put(f[0], f[1]);
                }
            }
        }
        return out;
    }
}
