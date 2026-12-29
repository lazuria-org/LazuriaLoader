package lazuria.multiplayer.rules;

/**
 * The answer to a refused click is the whole menu. A guest that closed it meanwhile drops that answer, and went on seeing
 * in its own inventory what the host never had there ({@code menus.refused-close}).
 */
public final class LateRefusal {
    /** Ticks an answer may be under way: two seconds, a slow line's there and back. */
    static final int UNDER_WAY = 40;
    private long at = Long.MIN_VALUE;

    /** A click was refused. */
    public void clickRefused(long now) {
        at = now;
    }

    /** At the menu's close: whether the guest is to be told its own inventory once more. Asked once for each refusal. */
    public boolean answerLost(long now) {
        boolean lost = at != Long.MIN_VALUE && now - at <= UNDER_WAY;
        at = Long.MIN_VALUE;
        return lost;
    }
}
