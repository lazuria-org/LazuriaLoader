import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What became of each recipe of the mods when what is 1.2.5's own is kept out. A recipe may ask for a stand-in, make
 * less or go, but it never makes another thing than it did: one that does is named and fails. It reads the logs of two starts of
 * the same mods with {@code -Dlazuria.bridge125.beta-audit=on}, the second with {@code -Dlazuria.bridge125.beta-only=off}.
 *
 * <pre>
 * java src/playtest/probes/accept/RecipesAudit.java LOG_BETA_ONLY LOG_WITH_ALL
 * </pre>
 */
public final class RecipesAudit {
    private static final String MARK = "[beta-recipe] ";
    private static final Pattern STACK = Pattern.compile("[^\\s\\[\\]()=|]+:-?\\d+x\\d+");
    /** How the tables of the mods name what a recipe makes. */
    private static final Pattern MADE = Pattern.compile("\\b(?:output|product|products|bottled)=");
    /** Planks of a kind Beta does not know are Beta's planks. */
    private static final Pattern PLANKS = Pattern.compile("tile\\.wood:[1-3]x");

    private RecipesAudit() {
    }

    public static void main(String[] args) throws IOException {
        Map<String, List<String>> beta = rows(Path.of(args[0]));
        Map<String, List<String>> all = rows(Path.of(args[1]));
        int same = 0;
        int swapped = 0;
        int less = 0;
        int gone = 0;
        int wrong = 0;
        for (Map.Entry<String, List<String>> table : all.entrySet()) {
            List<String> lost = new ArrayList<>(table.getValue());
            List<String> added = new ArrayList<>();
            for (String row : beta.getOrDefault(table.getKey(), new ArrayList<>())) {
                if (lost.remove(row)) {
                    same++;
                } else {
                    added.add(row);
                }
            }
            for (String row : added) {
                String asked = asked(row);
                String twin = lost.stream().filter(one -> asked != null && asked.equals(asked(one))).findFirst().orElse(null);
                String before = twin != null ? twin
                        : lost.stream().filter(one -> made(one).equals(made(row))).findFirst().orElse(null);
                if (twin != null && !made(twin).equals(made(row)) && products(twin).containsAll(products(row))) {
                    lost.remove(twin);
                    less++;
                    System.out.println("makes less           " + table.getKey() + ": " + twin + "\n                 now " + row);
                } else if (before == null || !made(before).equals(made(row))) {
                    wrong++;
                    System.out.println("MAKES ANOTHER THING  " + table.getKey() + ": " + row);
                } else {
                    lost.remove(before);
                    swapped++;
                    System.out.println("asks a stand-in      " + table.getKey() + ": " + before + "\n                 now " + row);
                }
            }
            for (String row : lost) {
                gone++;
                System.out.println("gone                 " + table.getKey() + ": " + row);
            }
        }
        for (String table : beta.keySet()) {
            if (!all.containsKey(table)) {
                wrong++;
                System.out.println("A TABLE OF ITS OWN   " + table);
            }
        }
        System.out.println(same + " the same, " + swapped + " ask a stand-in, " + less + " make less, " + gone + " gone, " + wrong + " wrong");
        if (same == 0 || wrong > 0) {
            System.exit(1);
        }
    }

    /** The rows of each table that name a stack, each with what stands in brackets in one order: a set has none. */
    private static Map<String, List<String>> rows(Path log) throws IOException {
        Map<String, List<String>> tables = new TreeMap<>();
        for (String line : new String(Files.readAllBytes(log), StandardCharsets.ISO_8859_1).split("\r?\n")) {
            int at = line.indexOf(MARK);
            int end = line.indexOf(": ", Math.max(at, 0) + MARK.length());
            if (at >= 0 && end > 0 && STACK.matcher(line.substring(end)).find()) {
                String table = line.substring(at + MARK.length(), end);
                String row = line.substring(end + 2);
                tables.computeIfAbsent(table, t -> new ArrayList<>()).add(MADE.matcher(row).find() ? ordered(row) : row);
            }
        }
        return tables;
    }

    /** The row with the chances of its products in one order. */
    private static String ordered(String row) {
        Matcher made = MADE.matcher(row);
        made.find();
        if (made.end() == row.length() || row.charAt(made.end()) != '[') {
            return row;
        }
        int end = row.indexOf(']', made.end());
        List<String> products = new ArrayList<>(List.of(row.substring(made.end() + 1, end).split(" ")));
        Collections.sort(products);
        return row.substring(0, made.end() + 1) + String.join(" ", products) + row.substring(end);
    }

    private static List<String> products(String row) {
        return List.of(made(row).replace("[", "").split(" "));
    }

    /** The row without what it makes, or null where its table does not name that. */
    private static String asked(String row) {
        return MADE.matcher(row).find() ? row.replace(made(row), "") : null;
    }

    /** What the row makes: what its table names so, else what a map leads to, else the one stack out of its list. */
    private static String made(String row) {
        Matcher named = MADE.matcher(row);
        if (named.find()) {
            int end = named.end() < row.length() && row.charAt(named.end()) == '[' ? row.indexOf(']', named.end())
                    : row.indexOf(' ', named.end());
            return PLANKS.matcher(row.substring(named.end(), end < 0 ? row.length() : end)).replaceAll("tile.wood:0x");
        }
        Matcher leads = Pattern.compile("^" + STACK.pattern() + "=(.*)$").matcher(row);
        if (leads.find()) {
            return leads.group(1);
        }
        int depth = 0;
        StringBuilder outside = new StringBuilder();
        for (char c : row.toCharArray()) {
            depth -= c == ']' ? 1 : 0;
            outside.append(depth <= (row.startsWith("[") ? 1 : 0) ? c : ' ');
            depth += c == '[' ? 1 : 0;
        }
        Matcher stack = STACK.matcher(outside);
        return stack.find() ? stack.group() : "a list of what is asked";
    }
}
