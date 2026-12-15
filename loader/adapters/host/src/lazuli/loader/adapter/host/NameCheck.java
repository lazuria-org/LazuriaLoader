package lazuli.loader.adapter.host;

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
