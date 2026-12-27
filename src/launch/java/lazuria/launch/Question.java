package lazuria.launch;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * What the plan cannot decide alone, in a player's words: each refusal that a line of {@code lazuria.toml} settles,
 * with an answer for each such line. A refusal no line settles is no question.
 */
final class Question {
    /** One answer: the mod, one line that tells it from the others, its archive, the line it writes, why it cannot be. */
    static final class Answer {
        final String name;
        final String note;
        final String archive;
        final String line;
        final String refused;

        Answer(String name, String note, String archive, String line, String refused) {
            this.name = name;
            this.note = note;
            this.archive = archive;
            this.line = line;
            this.refused = refused;
        }
    }

    final String title;
    final String text;
    /** What becomes of the one not picked. */
    final String other;
    final List<Answer> answers = new ArrayList<>();
    /** Shown on a page of its own ({@link GamePage}), not as a row of the list. */
    boolean whole;

    private Question(String title, String text, String other) {
        this.title = title;
        this.text = text;
        this.other = other;
    }

    /** Something to read, with nothing to choose. */
    static Question notice(String title, String text) {
        return new Question(title, text, "");
    }

    static List<Question> of(Resolve plan) {
        List<Question> out = new ArrayList<>();
        OldWorld old = OldWorld.of(plan);
        if (old != null) {
            Question world = new Question(old.title, old.text, old.needing);
            world.answers.add(new Answer(old.button, "", "", old.lines, null));
            world.whole = true;
            out.add(world);
        }
        for (String[] refusal : plan.refusals) {
            if (old != null && old.told.contains(refusal)) {
                continue;
            }
            Map<String, Object> extra = plan.refusalFields.getOrDefault(refusal[0] + " " + refusal[1], Resolve.object());
            List<?> fixes = list(extra.get("fixes"));
            if (refusal[0].startsWith("mods.") && !fixes.isEmpty()) {
                out.add(refusal[0].equals(JarModOrder.CODE) ? order(extra, fixes)
                        : list(extra.get("choices")).isEmpty() ? plain(refusal, fixes) : copies(refusal[1], extra));
            }
        }
        return out;
    }

    /** Two jar-mods that change one class: the first fix puts the second over the first. */
    private static Question order(Map<String, Object> extra, List<?> fixes) {
        List<?> pair = list(extra.get("archives"));
        List<?> types = list(extra.get("classes"));
        List<?> all = list(extra.get("changes"));
        Question out = new Question("", types.size() > 1 ? "Both change the same " + types.size() + " files"
                : String.valueOf(types.get(0)).length() < 4 ? "Both change the same file of the game" : "Both change " + types.get(0), "The other mod still loads, without this part.");
        for (int i = 1; i >= 0; i--) {
            String archive = String.valueOf(pair.get(i));
            Object count = all.get(i);
            out.answers.add(new Answer(stem(archive), "changes " + count + (count.equals(1) ? " file" : " files"), archive,
                    String.valueOf(fixes.get(1 - i)), null));
        }
        return out;
    }

    /** One mod in several ecosystems. */
    private static Question copies(String mod, Map<String, Object> extra) {
        Question out = new Question("", "Two versions of " + mod, "The other version stays off.");
        for (Object row : list(extra.get("choices"))) {
            Map<?, ?> choice = (Map<?, ?>) row;
            List<?> runs = list(choice.get("runs"));
            int also = list(choice.get("also_not_loaded")).size();
            Object refused = choice.get("refused");
            String archive = runs.isEmpty() ? "" : String.valueOf(runs.get(0));
            out.answers.add(new Answer(stem(archive), kind(String.valueOf(choice.get("copy")))
                    + (also == 0 ? "" : ", turns off " + also + (also == 1 ? " mod" : " mods")), archive,
                    String.valueOf(choice.get("fix")), refused == null ? null : String.valueOf(refused)));
        }
        return out;
    }

    /** Any other: the plan's own reason, and a card for each line. */
    private static Question plain(String[] refusal, List<?> fixes) {
        Question out = new Question("", refusal[1] + ": " + refusal[2].replaceFirst("; choose it: .*", ""), "");
        for (Object fix : fixes) {
            String line = String.valueOf(fix);
            out.answers.add(new Answer(line.substring(line.indexOf('\n') + 1, line.indexOf('=')).trim(),
                    kind(line.substring(line.indexOf('=') + 1).trim().replace("\"", "")), "", line, null));
        }
        return out;
    }

    private static String kind(String family) {
        switch (family) {
            case "classic":
                return "for Beta 1.7.3";
            case "stationapi":
                return "for StationAPI";
            case "bridge-1.2.5":
            case "1.2.5":
                return "for Minecraft 1.2.5";
            default:
                return "version " + family;
        }
    }

    private static String stem(String archive) {
        return archive.substring(archive.lastIndexOf('/') + 1).replaceFirst("\\.(jar|zip)$", "").replace('_', ' ');
    }

    private static List<?> list(Object value) {
        return value instanceof List ? (List<?>) value : new ArrayList<>();
    }
}
