package lazuria.multiplayer.rules;

/**
 * Where a host last had a guest's player (rule {@code guest.mod-place}). Only the guest's own moves and the host's
 * placements take it anywhere, so a player found a block or more from there was moved by a mod's code: a teleporter, a
 * blink, a portal seal. Its client knows nothing of it and is told its place once. Less than a block stays the
 * client's word, as before: a mod that pushes a player a little each tick would otherwise hold it with a placement each
 * tick.
 */
public final class KnownPlace {
    private static final double FAR = 1.0;
    private boolean known;
    private double x;
    private double feet;
    private double z;

    /** The host has the player here now. */
    public void at(double x, double feet, double z) {
        this.x = x;
        this.feet = feet;
        this.z = z;
        known = true;
    }

    /** Whether a player there was moved by something else than its own moves and the host's placements. */
    public boolean moved(double x, double feet, double z) {
        double dx = x - this.x;
        double dy = feet - this.feet;
        double dz = z - this.z;
        return known && dx * dx + dy * dy + dz * dz >= FAR * FAR;
    }
}
