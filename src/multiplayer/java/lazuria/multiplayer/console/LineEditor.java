package lazuria.multiplayer.console;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

/**
 * The console's line being typed, with history and tab completion: the editing model only, no
 * terminal. The first word completes to a command name, later words to an online player's name; a
 * single match completes with a space, several complete to their common start and are listed.
 */
public final class LineEditor {
    private static final int HISTORY = 100;
    private final List<String> history = new ArrayList<>();
    private StringBuilder line = new StringBuilder();
    private int cursor;
    /** Where up and down stand in the history; {@code history.size()} is the line being typed. */
    private int recalled;
    private String typed = "";

    public String line() {
        return line.toString();
    }

    public int cursor() {
        return cursor;
    }

    public void insert(char c) {
        line.insert(cursor++, c);
    }

    public void backspace() {
        if (cursor > 0) {
            line.deleteCharAt(--cursor);
        }
    }

    public void delete() {
        if (cursor < line.length()) {
            line.deleteCharAt(cursor);
        }
    }

    public void left() {
        cursor = Math.max(0, cursor - 1);
    }

    public void right() {
        cursor = Math.min(line.length(), cursor + 1);
    }

    public void home() {
        cursor = 0;
    }

    public void end() {
        cursor = line.length();
    }

    public void clear() {
        set("");
    }

    /** Up: the previous line of the history (the line being typed is kept for down). */
    public void up() {
        if (recalled == history.size()) {
            typed = line();
        }
        if (recalled > 0) {
            set(history.get(--recalled));
        }
    }

    public void down() {
        if (recalled < history.size()) {
            recalled++;
            set(recalled == history.size() ? typed : history.get(recalled));
        }
    }

    /** Enter: the line goes out and into the history (not twice in a row, not when blank). */
    public String submit() {
        String out = line();
        if (!out.trim().isEmpty() && (history.isEmpty() || !history.get(history.size() - 1).equals(out))) {
            history.add(out);
            if (history.size() > HISTORY) {
                history.remove(0);
            }
        }
        recalled = history.size();
        typed = "";
        set("");
        return out;
    }

    /** Tab: completes the word before the cursor; returns the candidates to show when there are several. */
    public List<String> complete(Collection<String> commands, Collection<String> players) {
        String before = line.substring(0, cursor);
        int start = before.lastIndexOf(' ') + 1;
        String word = before.substring(start).toLowerCase(Locale.ROOT);
        List<String> matches = new ArrayList<>();
        for (String c : start == 0 ? commands : players) {
            if (c.toLowerCase(Locale.ROOT).startsWith(word) && !matches.contains(c)) {
                matches.add(c);
            }
        }
        if (matches.isEmpty()) {
            return matches;
        }
        String common = matches.get(0);
        for (String m : matches) {
            common = commonStart(common, m);
        }
        String replacement = matches.size() == 1 ? common + " " : common;
        line.replace(start, cursor, replacement);
        cursor = start + replacement.length();
        return matches.size() == 1 ? new ArrayList<String>() : matches;
    }

    private static String commonStart(String a, String b) {
        int n = 0;
        while (n < a.length() && n < b.length()
                && Character.toLowerCase(a.charAt(n)) == Character.toLowerCase(b.charAt(n))) {
            n++;
        }
        return a.substring(0, n);
    }

    private void set(String text) {
        line = new StringBuilder(text);
        cursor = text.length();
    }
}
