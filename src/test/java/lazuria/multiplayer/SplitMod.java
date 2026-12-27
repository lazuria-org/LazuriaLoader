package lazuria.multiplayer;

import java.util.ArrayList;
import java.util.List;
import lazuria.multiplayer.modcode.PlayerTicks;

/** A mod whose tick hook mixes world work with a player-only call, for the call-level side split. */
public final class SplitMod {
    final List<String> log = new ArrayList<>();

    public boolean OnTickInGame(SplitGame game) {
        worldWork(game);
        playerWork(game);
        return true;
    }

    private void worldWork(SplitGame game) {
        log.add("world " + game.world.hashCode());
    }

    private void playerWork(SplitGame game) {
        log.add("player " + game.player + (PlayerTicks.guestPass() ? " guest" : ""));
    }
}
