package lazuria.launch;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Asks the player what the plan cannot decide, all of it on one {@link GameScreen}, and keeps each answer in
 * {@code lazuria.toml}. The plan is made again after that, since an answer can raise another question. With no
 * screen, on a server and on a dedicated host nothing is asked: the plan's refusal stops the launch.
 */
final class Answers {
    private Answers() {
    }

    static Resolve plan(Path gameDir, boolean server) throws IOException {
        Resolve plan = Resolve.plan(gameDir, server);
        List<Question> open = Question.of(plan);
        GameScreen screen = server || open.isEmpty() ? null : GameScreen.open(gameDir);
        Set<String> given = new HashSet<>();
        try {
            while (screen != null && !open.isEmpty()) {
                List<Question.Answer> answers = screen.ask(open);
                if (answers == null || answers.stream().allMatch(a -> given.contains(a.line))) {
                    break; // closed, or the answers did not settle their questions
                }
                for (Question.Answer answer : answers) {
                    given.add(answer.line);
                    keep(gameDir.resolve("lazuria.toml"), answer.line);
                }
                plan = Resolve.plan(gameDir, false);
                open = Question.of(plan);
            }
            return plan;
        } finally {
            if (screen != null) {
                screen.close();
            }
        }
    }

    /** Writes a line, or several, given under their table's name, and leaves the rest of the file as it is. */
    static void keep(Path file, String answer) throws IOException {
        String[] rows = answer.split("\n");
        if (rows.length > 2) {
            for (int i = 1; i < rows.length; i++) {
                keep(file, rows[0] + "\n" + rows[i]);
            }
            return;
        }
        String table = answer.substring(0, answer.indexOf('\n'));
        String line = answer.substring(answer.indexOf('\n') + 1);
        String text = Files.isRegularFile(file) ? lazuria.launch.inputs.SettingsText.read(file, StandardCharsets.UTF_8) : "";
        String end = text.contains("\r\n") ? "\r\n" : "\n";
        List<String> lines = new ArrayList<>(text.isEmpty() ? new ArrayList<>() : Arrays.asList(text.split("\r?\n", -1)));
        if (!lines.isEmpty() && lines.get(lines.size() - 1).isEmpty()) {
            lines.remove(lines.size() - 1);
        }
        int at = -1;
        for (int i = 0; i < lines.size() && at < 0; i++) {
            at = lines.get(i).trim().equals(table) ? i : -1;
        }
        if (at < 0) {
            if (!lines.isEmpty()) {
                lines.add("");
            }
            lines.add(table);
            lines.add(line);
        } else {
            int same = at + 1;
            while (same < lines.size() && !lines.get(same).trim().startsWith("[") && !key(lines.get(same)).equals(key(line))) {
                same++;
            }
            if (same < lines.size() && key(lines.get(same)).equals(key(line))) {
                lines.set(same, table.equals("[mods.over]") ? both(lines.get(same), line) : line);
            } else {
                lines.add(at + 1, line);
            }
        }
        Files.write(file, (String.join(end, lines) + end).getBytes(StandardCharsets.UTF_8));
    }

    /** A jar-mod that goes over one more: the files of both lines in a list. */
    private static String both(String old, String line) {
        Set<String> under = new java.util.LinkedHashSet<>(ResolvePrefs.items(value(old)));
        under.addAll(ResolvePrefs.items(value(line)));
        return line.substring(0, line.indexOf('=')) + "= [\"" + String.join("\", \"", under) + "\"]";
    }

    private static String key(String line) {
        return line.trim().startsWith("#") || line.indexOf('=') < 0 ? "" : line.substring(0, line.indexOf('=')).trim().replace("\"", "");
    }

    private static String value(String line) {
        return line.substring(line.indexOf('=') + 1).trim();
    }
}
