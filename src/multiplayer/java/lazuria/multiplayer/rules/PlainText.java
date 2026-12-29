package lazuria.multiplayer.rules;

/**
 * What a guest writes, as the official server takes it (rule {@code text.letters}): the game's font has a list of
 * letters, a chat line with any other ends the connection, and a sign's line with any other shows as {@code !?}. The section
 * sign that colours is none of them, nor are the control characters a terminal obeys.
 */
public final class PlainText {
    private static final int SHOWN = 200;

    private PlainText() {
    }

    /** Whether the font has each letter of the text; with a list that could not be read, all but the known bad ones. */
    public static boolean inFont(String text, String letters) {
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (letters.isEmpty() ? c == '\u00a7' || Character.isISOControl(c) : letters.indexOf(c) < 0) {
                return false;
            }
        }
        return true;
    }

    /** A sign's lines as they are kept. */
    public static String[] signLines(String[] lines, String letters) {
        String[] out = lines.clone();
        for (int i = 0; i < out.length; i++) {
            out[i] = inFont(out[i], letters) ? out[i] : "!?";
        }
        return out;
    }

    /** What a client says of itself, for a line of the log: on one line, nothing a terminal obeys, and no page of it. */
    public static String logged(String text) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < text.length() && i < SHOWN; i++) {
            out.append(Character.isISOControl(text.charAt(i)) ? '?' : text.charAt(i));
        }
        return out.append(text.length() > SHOWN ? "..." : "").toString();
    }
}
