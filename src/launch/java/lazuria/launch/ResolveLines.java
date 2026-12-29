package lazuria.launch;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

/** The resolver's plan as lines: the {@code resolve} command, the agreement a guest shares with its host, and the human report. */
final class ResolveLines {
    private ResolveLines() {
    }

    /**
     * {@code Launch resolve [--dry-run] [--json] [--server] --gameDir DIR}: prints the report, or the JSON plan with
     * {@code --json}; writes both into the game folder unless {@code --dry-run}. Exits 1 when anything is refused.
     */
    static void resolve(String[] args) throws java.io.IOException {
        java.util.List<String> flags = java.util.Arrays.asList(args);
        java.nio.file.Path dir = Launch.gameDir(args);
        boolean dry = flags.contains("--dry-run");
        Resolve plan = plan(dir, flags.contains("--server"), dry);
        String fingerprint = dry ? plan.fingerprint() : plan.write(dir);
        System.out.print(flags.contains("--json") ? ResolveJson.plan(plan, ResolveLastLaunch.read(dir, fingerprint))
                : plan.report(fingerprint));
        System.exit(plan.refusals.isEmpty() ? 0 : 1);
    }

    static Resolve plan(java.nio.file.Path dir, boolean server, boolean dry) throws java.io.IOException {
        ResolvePrefs prefs = ResolvePrefs.read(dir);
        if (dry) {
            // A live answer would replace the saved host choices during an inspection.
            prefs.join = false;
        }
        return Resolve.plan(dir, server, prefs);
    }

    /**
     * The decisions a guest must share with its host, without file names (two machines name the same
     * archive differently): the ecosystems, each conflict's kind, subject and reason, each rule and
     * each refusal, under a first line with their SHA-256; with 1.2.5 mods, each 1.2.5 archive's
     * SHA-256, the mod set the 1.2.5 channel is opened for. Empty for an identity plan without 1.2.5
     * mods, so a single ecosystem's login is unchanged.
     */
    static String agreementOf(Resolve plan) {
        if (plan.identity() && plan.mods125.isEmpty()) {
            return "";
        }
        StringBuilder lines = new StringBuilder("plan ecosystems " + String.join(" ", plan.ecosystems.keySet()) + "\n");
        // the 1.2.5 custom payload channel exists only for this mod set (bridge-125.md, "Multiplayer")
        plan.mods125.forEach(mod -> lines.append(Resolve.MODS_125).append(mod).append('\n'));
        for (String[] c : plan.conflicts) {
            if (c[0].equals(ResolveCollisions.CONFLICT) || c[0].equals(JarModOrder.CODE)) {
                continue; // read from each machine's own files; the id tables compare the numbers themselves
            }
            lines.append("plan conflict ").append(c[0]).append(' ').append(c[1]).append(": ").append(c[3]).append('\n');
        }
        ResolveIds.lines(plan.ids, lines);
        for (String[] r : plan.rules) {
            lines.append("plan rule ").append(r[0]).append(": ").append(r[1]).append('\n');
        }
        for (String[] r : plan.refusals) {
            lines.append("plan refused ").append(r[0]).append(": ").append(r[2]).append('\n');
        }
        return "plan fingerprint " + Resolve.sha256(lines.toString().getBytes(StandardCharsets.UTF_8)) + "\n" + lines;
    }

    /** How a mod's copy was settled: its family, by whom, with the evidence. */
    static String settledOf(ResolveSettle.Settled s) {
        return (s.family.isEmpty() ? "no copy" : "the " + s.family + " copy") + ", settled by " + s.by
                + (s.evidence.isEmpty() ? "" : ": " + String.join("; ", s.evidence));
    }

    /** The human report: one line per decision. */
    static String reportOf(Resolve plan, String fingerprint) {
        StringBuilder out = new StringBuilder();
        out.append(Resolve.SCHEMA).append(' ').append(plan.identity() ? "identity" : "resolved").append(' ')
                .append(fingerprint).append('\n');
        for (Map.Entry<String, List<String>> e : plan.ecosystems.entrySet()) {
            out.append("ecosystem ").append(e.getKey()).append(' ').append(String.join(" ", e.getValue())).append('\n');
        }
        for (String[] c : plan.conflicts) {
            out.append("conflict ").append(c[0]).append(' ').append(c[1]).append(": ").append(c[3]).append(" -> ")
                    .append(c[4]).append('\n');
        }
        for (String line : plan.sameMod) {
            out.append("evidence ").append(ResolveMods.KIND).append(' ').append(line).append('\n');
        }
        plan.settled.forEach((mod, s) -> out.append("settled ").append(ResolveMods.KIND).append(' ').append(mod)
                .append(": ").append(settledOf(s)).append('\n'));
        plan.folders.forEach((mod, copies) -> copies.forEach(f -> out.append("files ")
                .append(ResolveFolders.line(mod, f)).append('\n')));
        for (String[] i : plan.ids) {
            out.append("ids ").append(i[0]).append(' ').append(i[1]).append(' ').append(i[2]).append(": ").append(i[3])
                    .append('\n');
        }
        for (String[] r : plan.rules) {
            out.append("rule ").append(r[0]).append(": ").append(r[1]).append('\n');
        }
        for (String[] r : plan.refusals) {
            out.append("refused ").append(r[0]).append(' ').append(r[1]).append(": ").append(r[2]).append('\n');
        }
        for (String[] r : plan.refusals) {
            Object fixes = plan.refusalFields.getOrDefault(r[0] + " " + r[1], Resolve.object()).get("fixes");
            for (Object fix : fixes instanceof List ? (List<?>) fixes : java.util.Collections.emptyList()) {
                out.append("fix ").append(r[0]).append(' ').append(r[1]).append(": ").append(String.valueOf(fix).replace("\n", " ")).append('\n');
            }
        }
        for (String warning : plan.warnings) {
            out.append("warning ").append(warning).append('\n');
        }
        out.append(plan.refusals.size()).append(" unresolved\n");
        return out.toString();
    }

}
