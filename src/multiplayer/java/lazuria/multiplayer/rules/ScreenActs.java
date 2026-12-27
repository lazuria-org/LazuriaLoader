package lazuria.multiplayer.rules;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Which of a guest's messages are a second copy of an act (rule {@code menus.host-screen}). The host gives its own copy
 * of a 1.2.5 mod's screen each input of the guest's; the guest's screen, run by the same input, may also send its mod's
 * packet for it. The replay is the act, as it runs the single-player code the mod was compared in, and a client build
 * often lacks the half a packet needs. So a message sent during an input the host replayed is dropped, and every other
 * one acts: sent outside an input, or during one the host could not replay (no such screen, or it threw). One guest's.
 */
public final class ScreenActs {
    /** An input's messages come right behind it: the numbers of so many inputs back are enough. */
    private static final int KEPT = 16;
    private final Set<Integer> replayed = new LinkedHashSet<>();
    private String closed;
    private int marked;

    /** The host gave its screen the input and the screen took it without an error. */
    public void replayed(int input) {
        replayed.add(input);
        if (replayed.size() > KEPT) {
            replayed.remove(replayed.iterator().next());
        }
    }

    /** The host ran the closing code of the screen before the guest told of it (its menu's own packet came first). */
    public void closed(String screenClass) {
        closed = screenClass;
    }

    /** The guest tells that its screen closes, as that input: whether the host ran the closing code already. */
    public boolean closing(int input, String screenClass) {
        boolean ran = screenClass.equals(closed);
        closed = null;
        if (ran) {
            replayed(input);
        }
        return ran;
    }

    /** The guest's next message was sent during that input. */
    public void mark(int input) {
        marked = input;
    }

    /** A message of the guest's arrives: whether the host drops it. The mark is for one message. */
    public boolean drops() {
        int input = marked;
        marked = 0;
        return input != 0 && replayed.contains(input);
    }
}
