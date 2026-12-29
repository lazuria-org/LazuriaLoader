package lazuria.multiplayer.rules;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The end of an online-mode name check as the official login verifier ends it. The login handler checks the protocol
 * version first and refuses an outdated login with no check; the verifier then reads the first line of
 * {@code checkserver.jsp}'s answer, admits {@code YES}, refuses any other line, and refuses with the error's text when
 * the check fails, an answer with no line included (its comparison of that line throws).
 */
public final class NameCheck {
    /** A refusal's message, which a failed check follows with its error. */
    public static final String REFUSAL = "Failed to verify username!";

    private NameCheck() {
    }

    /**
     * What a dedicated host tells its owner as it starts with names unchecked (rule {@code login.unchecked-told}): the
     * official server's own warning, and what it means for the operators. The official advice to turn the check on is left
     * out, as the service it asks is gone and nobody could join.
     */
    public static List<String> unchecked(int operators) {
        List<String> lines = new ArrayList<>(Arrays.asList("**** SERVER IS RUNNING IN OFFLINE/INSECURE MODE!",
                "The server will make no attempt to authenticate usernames. Beware."));
        if (operators > 0) {
            lines.add("Whoever joins with a name in ops.txt (" + operators + " now) may run every command: on a host open to "
                    + "strangers, keep ops.txt empty and give commands from this console.");
        }
        return lines;
    }

    /** Whether the answer's first line admits the player; an answer with no line throws as the official read does. */
    public static boolean admits(String firstLine) {
        if (firstLine == null) {
            // a NullPointerException of its own, whose text has no detail on any Java, as on the official server's
            throw new NullPointerException();
        }
        return firstLine.equals("YES");
    }

    /** The refusal of a check that failed with {@code error}. */
    public static String failedCheck(Exception error) {
        return REFUSAL + " [internal error " + error + "]";
    }
}
