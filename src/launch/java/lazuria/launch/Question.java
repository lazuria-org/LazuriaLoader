package lazuria.launch;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * What the plan cannot decide alone, in a player's words: each refusal that a line of {@code lazuria.toml} settles,
 * with an answer for each such line. A refusal no line settles is no question.
 */
final class Question {
    /** One answer: its button, what follows from it, the line it writes and, when it cannot be taken, why. */
    static final class Answer {
        final String label;
        final String detail;
        final String line;
        final String refused;

        Answer(String label, String detail, String line, String refused) {
            this.label = label;
            this.detail = detail;
            this.line = line;
            this.refused = refused;
        }
    }

    final String title;
    final String text;
    /** The question in one line, for a list of them. */
    final String brief;
    final List<Answer> answers = new ArrayList<>();

    private Question(String title, String text, String brief) {
        this.title = title;
        this.text = text;
        this.brief = brief;
    }

    /** Something to read, with nothing to choose. */
    static Question notice(String title, String text) {
        return new Question(title, text, title);
    }

    static List<Question> of(Resolve plan) {
        List<Question> out = new ArrayList<>();
        for (String[] refusal : plan.refusals) {
            Map<String, Object> extra = plan.refusalFields.getOrDefault(refusal[0] + " " + refusal[1], Resolve.object());
            List<?> fixes = list(extra.get("fixes"));
            if (!refusal[0].startsWith("mods.") || fixes.isEmpty()) {
                continue;
            }
            Question question = refusal[0].equals(JarModOrder.CODE) ? order(plan, extra, fixes)
                    : list(extra.get("choices")).isEmpty() ? plain(refusal, fixes) : copies(plan, refusal[1], extra);
            out.add(question);
        }
        return out;
    }

    /** Two jar-mods that change one class: the first fix puts the second over the first. */
    private static Question order(Resolve plan, Map<String, Object> extra, List<?> fixes) {
        List<?> pair = list(extra.get("archives"));
        String a = String.valueOf(pair.get(0));
        String b = String.valueOf(pair.get(1));
        List<?> types = list(extra.get("classes"));
        Question out = new Question("Two mods change the same part of the game", stem(a) + " and " + stem(b)
                + " both change " + (types.size() == 1 ? "one file" : types.size() + " files") + ", and only one version can"
                + " run. Which mod should win there? The other still loads, but what it does there may not work. If one is a"
                + " patch for the other, choose the patch.", stem(a) + " and " + stem(b) + " both change " + (types.size() > 1
                ? types.size() + " files" : String.valueOf(types.get(0)).length() < 4 ? "a file of the game" : types.get(0)) + ":");
        out.answers.add(new Answer(stem(b), file(b) + named(plan, b) + " wins. The other still loads, but the part both change may not work", String.valueOf(fixes.get(0)), null));
        out.answers.add(new Answer(stem(a), file(a) + named(plan, a) + " wins. The other still loads, but the part both change may not work", String.valueOf(fixes.get(1)), null));
        return out;
    }

    /** One mod in several ecosystems. */
    private static Question copies(Resolve plan, String mod, Map<String, Object> extra) {
        Question out = new Question("You have the same mod twice", "\"" + mod + "\" is here in more than one version, and only"
                + " one can run. Which one do you want? A world keeps the blocks and items of the version it was made with.", "\"" + mod + "\" is here in more than one version:");
        for (Object row : list(extra.get("choices"))) {
            Map<?, ?> choice = (Map<?, ?>) row;
            List<?> also = list(choice.get("also_not_loaded"));
            Object refused = choice.get("refused");
            out.answers.add(new Answer(kind(String.valueOf(choice.get("copy"))), files(list(choice.get("runs")))
                    + (also.isEmpty() ? "" : " - turns off " + files(also)),
                    String.valueOf(choice.get("fix")), refused == null ? null : String.valueOf(refused)));
        }
        return out;
    }

    /** Any other: the plan's own reason, and a button for each line. */
    private static Question plain(String[] refusal, List<?> fixes) {
        Question out = new Question("Lazuria needs your choice about \"" + refusal[1] + "\"", refusal[2].replaceFirst(
                "; choose it: .*", "."), "\"" + refusal[1] + "\": " + refusal[2]);
        for (Object fix : fixes) {
            String line = String.valueOf(fix);
            String value = line.substring(line.indexOf('=') + 1).trim().replace("\"", "");
            out.answers.add(new Answer(line.substring(line.indexOf('\n') + 1, line.indexOf('=')).trim() + ": " + value,
                    "", line, null));
        }
        return out;
    }

    private static String kind(String family) {
        switch (family) {
            case "classic":
                return "The Beta 1.7.3 version";
            case "stationapi":
                return "The StationAPI version";
            case "bridge-1.2.5":
                return "The Minecraft 1.2.5 version";
            default:
                return "The " + family + " version";
        }
    }

    /** The name the mod gives itself, when its file has another. */
    private static String named(Resolve plan, String archive) {
        String name = plan.names.getOrDefault(archive, "");
        return name.isEmpty() || stem(archive).equalsIgnoreCase(name) ? "" : " (" + name + ")";
    }

    private static String stem(String archive) {
        return file(archive).replaceFirst("\\.(jar|zip)$", "").replace('_', ' ');
    }

    private static String file(String archive) {
        return archive.substring(archive.lastIndexOf('/') + 1);
    }

    private static String files(List<?> archives) {
        List<String> out = new ArrayList<>();
        archives.forEach(a -> out.add(file(String.valueOf(a))));
        return String.join(", ", out);
    }

    private static List<?> list(Object value) {
        return value instanceof List ? (List<?>) value : new ArrayList<>();
    }
}
