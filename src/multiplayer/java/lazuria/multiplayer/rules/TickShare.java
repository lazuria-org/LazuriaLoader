package lazuria.multiplayer.rules;

/**
 * How much of a tick one guest's screen may take of everybody's (rule {@code menus.input-share}). Before each input the
 * host lays out and draws its copy of a mod's screen, the dearest thing a small packet asks for, and a tick handles a
 * hundred packets of each guest. So many inputs in a tick are drawn for, more than hands make; what comes past them, as
 * after a host that stood still, is given to the screen as it was drawn last. One guest's.
 */
public final class TickShare {
    static final int DRAWN = 20;
    private long tick = Long.MIN_VALUE;
    private int taken;

    /** Whether one more is drawn for in that tick. */
    public boolean one(long now) {
        taken = now == tick ? Math.min(taken + 1, DRAWN + 1) : 1;
        tick = now;
        return taken <= DRAWN;
    }
}
