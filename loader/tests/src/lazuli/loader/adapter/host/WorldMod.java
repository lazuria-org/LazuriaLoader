package lazuli.loader.adapter.host;

import java.util.ArrayList;
import java.util.List;

/** A mod whose tick hook works on the world and never reads the local player. */
public final class WorldMod {
    final List<String> log = new ArrayList<>();

    public boolean OnTickInGame(SplitGame game) {
        if (game.world.equals("overworld")) {
            log.add("world");
        }
        return true;
    }
}
