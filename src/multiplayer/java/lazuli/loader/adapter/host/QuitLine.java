package lazuli.loader.adapter.host;

/**
 * The console line of a playing guest that leaves, as the official server logs it: its network handler's error
 * handling logs a quit or a lost connection with the connection's reason, while its kick logs the player out with no
 * line, and the kicked connection's later end finds no handler left to log it.
 */
public final class QuitLine {
    private QuitLine() {
    }

    /** The line for player {@code name} leaving with {@code reason}; null when the host kicked it. */
    public static String of(String name, String reason, boolean kicked) {
        return kicked ? null : name + " lost connection: " + reason;
    }
}
