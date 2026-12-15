package lazuli.loader.launch;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * What only a launch knows, as the dry run's {@code last_launch} (loader/docs/RESOLVER.md, "Schema"): the recipe
 * plan ({@code resolver-recipes.txt}, headed by the plan fingerprint it was made under), the id record
 * ({@code resolver-ids.txt}, made by the launch {@value #STAMP} names) and the findings made as the game ran
 * ({@value #FINDINGS}: id conflicts, unreserved classic numbers, texture binders left undrawn, achievement pages
 * joined), each marked current when its plan is the dry run's.
 */
final class ResolveLastLaunch {
    /** The plan fingerprint of the last launch with several ecosystems, written as it starts. */
    static final String STAMP = "resolver-launch.txt";
    static final String RECIPES = "resolver-recipes.txt";
    /** The header line of a record made under a plan. */
    static final String PLAN = "# plan ";
    /** Rule {@code resolve.launch-findings}: the findings a launch makes as the game runs, headed by its plan. */
    static final String FINDINGS = "resolver-findings.txt";

    private ResolveLastLaunch() {
    }

    /** Names the launch's plan, and starts its findings record empty under it. */
    static void stamp(Path gameDir, String fingerprint) throws IOException {
        Files.write(gameDir.resolve(STAMP), (PLAN + fingerprint + "\n").getBytes(StandardCharsets.UTF_8));
        Files.write(gameDir.resolve(FINDINGS), (PLAN + fingerprint + "\n").getBytes(StandardCharsets.UTF_8));
    }

    /** The section, or null when no launch with several ecosystems left records. */
    static Map<String, Object> read(Path gameDir, String fingerprint) throws IOException {
        String launched = plan(gameDir.resolve(STAMP));
        Path recipes = gameDir.resolve(RECIPES);
        if (launched == null && !Files.isRegularFile(recipes)) {
            return null;
        }
        Map<String, Object> out = Resolve.object();
        out.put("plan", String.valueOf(launched));
        out.put("current", fingerprint.equals(launched));
        if (Files.isRegularFile(recipes)) {
            Map<String, Object> section = Resolve.object();
            String made = plan(recipes);
            section.put("plan", String.valueOf(made));
            section.put("current", fingerprint.equals(made));
            section.put("lines", lines(recipes, ""));
            out.put("recipes", section);
        }
        Path ids = gameDir.resolve(ResolveIds.RECORD_FILE);
        if (Files.isRegularFile(ids)) {
            Map<String, Object> section = Resolve.object();
            section.put("plan", String.valueOf(launched));
            section.put("current", fingerprint.equals(launched));
            section.put("entries", lines(ids, "").size());
            section.put("dimensions", lines(ids, "dimension "));
            out.put("ids_record", section);
        }
        Path findings = gameDir.resolve(FINDINGS);
        if (Files.isRegularFile(findings)) {
            Map<String, Object> section = Resolve.object();
            String made = plan(findings);
            section.put("plan", String.valueOf(made));
            section.put("current", fingerprint.equals(made));
            section.put("lines", lines(findings, ""));
            out.put("findings", section);
        }
        return out;
    }

    private static String plan(Path file) throws IOException {
        if (!Files.isRegularFile(file)) {
            return null;
        }
        for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
            if (line.startsWith(PLAN)) {
                return line.substring(PLAN.length()).trim();
            }
        }
        return null;
    }

    private static List<Object> lines(Path file, String prefix) throws IOException {
        List<Object> out = new ArrayList<>();
        for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
            if (!line.startsWith("#") && !line.trim().isEmpty() && line.startsWith(prefix)) {
                out.add(line);
            }
        }
        return out;
    }
}
