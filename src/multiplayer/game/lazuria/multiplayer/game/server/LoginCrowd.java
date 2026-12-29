package lazuria.multiplayer.game.server;

import java.util.ArrayList;
import java.util.List;
import lazuria.multiplayer.game.guest.Guest;
import lazuria.multiplayer.rules.LoginWait;

/** The connections that wait for a login, as a new one comes in (rule {@code login.crowd}, {@link LoginWait}). */
final class LoginCrowd {
    private LoginCrowd() {
    }

    /** Takes the connection in; when too many of its address wait, the longest waiting go. */
    static void enters(List<Guest> guests, Guest guest) {
        guests.add(guest);
        List<Guest> waiting = new ArrayList<>();
        for (Guest g : guests) {
            if (g.player == null && !g.closed && g.address.equals(guest.address)) {
                waiting.add(g);
            }
        }
        for (Guest g : LoginWait.tooMany(waiting)) {
            g.end("Too many connections are waiting to log in");
        }
    }
}
