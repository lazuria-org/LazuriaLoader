package lazuria.multiplayer.rules;

/**
 * A place and a motion a host tells a joined client of in save data (rule {@code guest.host-places}). The game's own packets
 * hold them in few bits; save data holds any number, and an entity with a look of 1e30 degrees or a place past the end of the
 * world held the client for good at its next tick.
 */
public final class ToldPlace {
    /** The official server's bound of a player's place. */
    private static final double WORLD = 3.2e7;
    /** Far above and below what falls or flies. */
    private static final double HIGH = 1.0e5;

    private ToldPlace() {
    }

    /** Whether something can be there. */
    public static boolean there(double x, double y, double z) {
        return Math.abs(x) <= WORLD && Math.abs(z) <= WORLD && Math.abs(y) <= HIGH;
    }

    /** A motion as it is told, or none when it is no number or further than a hundred blocks a tick. */
    public static double motion(double told) {
        return Math.abs(told) <= 100.0 ? told : 0.0;
    }
}
