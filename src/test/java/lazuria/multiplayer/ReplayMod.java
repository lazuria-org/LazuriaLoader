package lazuria.multiplayer;

import java.util.ArrayList;
import java.util.List;
import lazuria.multiplayer.modcode.PlayerTicks;

/** A mod whose tick hook mixes a player effect with world work behind one branch: the call split cannot take it apart. */
public final class ReplayMod {
    final List<String> log = new ArrayList<>();

    public boolean OnTickInGame(SplitGame game) {
        if (game.world != null && game.world.equals("overworld")) {
            log.add("world and " + game.player + (PlayerTicks.guestPass() ? " guest" : ""));
        }
        return true;
    }
}
