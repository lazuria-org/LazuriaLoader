package lazuli.loader.adapter.host;

/**
 * Where the host last put a guest (login, respawn, a correction, a teleport), and whether the
 * guest's client has confirmed it. As on the original server, a guest's moves are ignored from the
 * moment a place is pending until its client echoes that place, so moves it sent before it
 * learned of the place do not count against it and do not bring another correction.
 */
public final class Placement {
    private boolean pending;
    private boolean known;
    private double x;
    private double feet;
    private double z;

    /** A place will be sent; until then, and until it is confirmed, no move counts. */
    public void hold() {
        pending = true;
        known = false;
    }

    /** The place just sent: the guest's x, the y of its feet and its z. */
    public void sent(double x, double feet, double z) {
        this.x = x;
        this.feet = feet;
        this.z = z;
        pending = true;
        known = true;
    }

    public boolean pending() {
        return pending;
    }

    /**
     * Whether a move packet counts. The echo of the pending place (the same x and z, the feet
     * within 0.1) confirms it and counts; anything else while a place is pending does not.
     */
    public boolean accepts(boolean hasPosition, double x, double feet, double z) {
        if (!pending) {
            return true;
        }
        double dy = feet - this.feet;
        if (known && hasPosition && x == this.x && z == this.z && dy * dy < 0.01) {
            pending = false;
            return true;
        }
        return false;
    }
}
