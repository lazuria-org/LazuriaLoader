package lazuli.loader.launch;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/**
 * The refusal of a mod no one settled ({@link ResolveSettle}): one finding naming each copy (archives, ecosystem,
 * evidence), what choosing it leaves out (the other copies and the archives that extend them,
 * {@link ResolveExtenders}) and the {@code lazuria.toml} line that chooses it.
 */
final class ResolveChoices {
    static final String CODE = "mods.same-mod-unsettled";

    private ResolveChoices() {
    }

    static void refuseUnsettled(Path gameDir, ResolveMods mods, String mod, List<ResolveModFiles> group)
            throws IOException {
        TreeSet<String> families = new TreeSet<>();
        group.forEach(f -> families.add(ResolveMods.family(f.ecosystem)));
        List<String> text = new ArrayList<>();
        List<Object> choices = new ArrayList<>();
        List<Object> fixes = new ArrayList<>();
        for (String family : families) {
            ResolveMods trial = new ResolveMods();
            trial.files.addAll(mods.files);
            trial.blocked.putAll(mods.blocked);
            trial.kept.putAll(mods.kept);
            List<Object> runs = new ArrayList<>();
            List<Object> evidence = new ArrayList<>();
            List<Object> out = new ArrayList<>();
            for (ResolveModFiles file : group) {
                if (ResolveMods.family(file.ecosystem).equals(family)) {
                    runs.add(file.archive);
                    evidence.add(file.archive + " (" + file.ecosystem + ", " + ResolveMods.evidence(file) + ")");
                    trial.kept.put(file.archive, mod);
                } else {
                    out.add(file.archive);
                    trial.blocked.put(file.archive, mod);
                }
            }
            ResolveExtenders.blockExtenders(gameDir, trial);
            List<Object> also = new ArrayList<>();
            trial.blocked.keySet().stream().filter(a -> !mods.blocked.containsKey(a) && !out.contains(a))
                    .forEach(also::add);
            String fix = ResolveSettle.fix(mod, family);
            Map<String, Object> choice = Resolve.object();
            choice.put("copy", family);
            choice.put("fix", ResolveSettle.toml(mod, family));
            choice.put("runs", runs);
            choice.put("evidence", evidence);
            choice.put("not_loaded", out);
            choice.put("also_not_loaded", also);
            StringBuilder line = new StringBuilder(fix + " runs " + join(evidence) + ", leaves out " + join(out));
            if (!also.isEmpty()) {
                line.append(" and with it ").append(join(also));
            }
            for (String held : ResolveDependents.held(gameDir, trial, also).values()) {
                trial.refusals.add(new String[] {"mods.same-mod-world", mod, held + ", which this choice leaves out"});
            }
            for (String[] r : trial.refusals) {
                line.append(" (refused: ").append(r[1]).append(' ').append(r[2]).append(')');
                choice.put("refused", r[1] + ": " + r[2]);
            }
            text.add(line.toString());
            choices.add(choice);
            fixes.add(ResolveSettle.toml(mod, family));
        }
        String[] refusal = {CODE, mod, "one mod in " + String.join(" and ", families) + ", and no saved world holds"
                + " content of any copy; choose the copy in lazuria.toml: " + String.join("; ", text)};
        mods.refusals.add(refusal);
        Map<String, Object> extra = Resolve.object();
        List<String> archives = new ArrayList<>();
        group.forEach(f -> archives.add(f.archive));
        extra.put("claims", String.join(" ", archives));
        extra.put("fixes", fixes);
        extra.put("choices", choices);
        mods.extra.put(CODE + " " + mod, extra);
    }

    private static String join(List<Object> items) {
        List<String> out = new ArrayList<>();
        items.forEach(i -> out.add(String.valueOf(i)));
        return String.join(" ", out);
    }
}
