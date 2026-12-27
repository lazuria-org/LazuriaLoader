package lazuli.loader.adapter.host;

/**
 * When a joined client's own player dies. Single player runs the player class's death code (where
 * mods' player bases hook in) at the hit that kills; a network client only takes the server's health
 * and never runs it. A joined client sees the death as a hit from the host's health packet that takes
 * the same player from alive to dead: a player that logs in dead, or whose first health is already
 * dead, took no hit and did not die here.
 */
public final class OwnDeath {
    private Object player;
    private int health;

    /**
     * Called once a tick with the client's player, its health and its hurt timer; true only on the
     * tick that player died.
     */
    public boolean died(Object player, int health, int hurtTime) {
        boolean died = player != null && player == this.player && this.health > 0 && health <= 0 && hurtTime > 0;
        this.player = player;
        this.health = health;
        return died;
    }
}
