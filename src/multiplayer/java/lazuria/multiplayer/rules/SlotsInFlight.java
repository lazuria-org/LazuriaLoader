package lazuria.multiplayer.rules;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * The slots of a guest's open menu the host told it of a moment ago (rule {@code menus.crossed-move}). A guest that
 * moves a stack with shift sees it go at once, and what it saw is not echoed. When the host told of a slot at that
 * moment, the message arrives after the move: an emptied slot the stack went to showed empty from then on, with the
 * stack still in it on the host. Such a move is answered with the whole menu.
 */
public final class SlotsInFlight {
    /** How long a message may take to a guest and its click back, in ticks. */
    static final int AWAY = 10;
    private final Map<Integer, Long> told = new HashMap<>();
    private final Set<Integer> moved = new HashSet<>();
    private int window = -1;

    /** The host sends the slot of the menu {@code menu} at {@code tick}. */
    public void told(int menu, int slot, long tick) {
        if (menu != window) {
            told.clear();
            window = menu;
        }
        told.put(slot, tick);
    }

    /** A move begins: what the guest's other acts changed is not its. */
    public void begin() {
        moved.clear();
    }

    /** The click running changed the slot, which is not sent. */
    public void moved(int slot) {
        moved.add(slot);
    }

    /**
     * Whether the move just made crossed a message: one of the same tick, whose slot the guest may have used and the
     * host not, or one still on its way for a slot the move changed.
     */
    public boolean crossed(int menu, long tick) {
        boolean crossed = false;
        if (menu == window) {
            told.values().removeIf(at -> tick - at > AWAY);
            for (Map.Entry<Integer, Long> one : told.entrySet()) {
                crossed |= one.getValue() == tick || moved.contains(one.getKey());
            }
        }
        return crossed;
    }
}
