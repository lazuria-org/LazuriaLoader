package lazuli.loader.adapter.host;

/** A mod whose tick hook reads the player and the world and advances another class's state (its own simulation). */
public final class ForeignMod {
    /** The simulation's clock, an object of another class than the mod's. */
    public static final class Clock {
        int ticks;
    }

    static final Clock CLOCK = new Clock();

    public boolean OnTickInGame(SplitGame game) {
        if (game.world.equals("overworld") && game.player != null) {
            CLOCK.ticks++;
        }
        return true;
    }
}
