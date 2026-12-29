package lazuria.multiplayer.rules;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.concurrent.Semaphore;

/**
 * Who may try the remote console's password, and how often (rule {@code rcon.guesses}): eight connections at a time, ten
 * seconds each to log in, and a wrong password costs its connection a second and then its end. Without it a stranger tried
 * passwords as fast as the wire took them, and each connection held a thread for two minutes.
 */
public final class RconLogin {
    public static final int LOGIN_MILLIS = 10_000;
    public static final int WRONG_MILLIS = 1_000;
    private static final int CLIENTS = 8;
    private final Semaphore places = new Semaphore(CLIENTS);

    /** Whether there is a place for one more connection; it is given back with {@link #leaves}. */
    public boolean enters() {
        return places.tryAcquire();
    }

    public void leaves() {
        places.release();
    }

    /** Whether the password is the one, in a time that tells nothing of how much of it was right. */
    public static boolean admitted(String said, String password) {
        return !password.isEmpty() && MessageDigest.isEqual(said.getBytes(StandardCharsets.UTF_8),
                password.getBytes(StandardCharsets.UTF_8));
    }
}
