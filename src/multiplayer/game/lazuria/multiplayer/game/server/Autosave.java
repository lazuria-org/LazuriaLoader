package lazuria.multiplayer.game.server;

import java.util.ArrayList;
import java.util.List;
import lazuria.multiplayer.game.world.SaveOrder;

/**
 * When a host writes its worlds (rule {@code saves.interval}). The game saves a world every 40 ticks, and a mod may
 * write another number there: MangoPack has 4000, for a smoother single player, and a host killed after three minutes had
 * lost them. The host keeps its own time. Each player, the world's data and the chunks about the players are written
 * together, so none is of another moment than the rest; the other changed chunks one by one in the ticks between, as many
 * as the game would write at once: with a big pack those took 50 ms and more in one tick.
 */
final class Autosave {
    /** The game's own: so many changed chunks in so many ticks. */
    private static final int CHUNKS = 24;
    private static final int TICKS = 40;
    /** The game's own save never comes: the world's time does not get there. */
    private static final int NEVER = Integer.MAX_VALUE;
    private final Host host;
    private int owed;
    private int turn;
    private boolean together;

    Autosave(Host host) {
        this.host = host;
    }

    /** The end of the host's tick. */
    void tick() {
        List<Realms.Realm> realms = new ArrayList<>(host.realms.all());
        for (Realms.Realm realm : realms) {
            realm.world.lastSaveTime = NEVER; // its interval, for all its name in these mappings
            realm.saves.tick(realm.world);
        }
        if (host.savingOff) {
            return;
        }
        if (host.ticks % host.settings.autosaveEvery == 0) {
            together(realms);
            return;
        }
        owed = Math.min(owed + CHUNKS, 2 * TICKS);
        while (owed >= TICKS) {
            owed -= TICKS;
            one(realms);
        }
    }

    /** Whether the save that begins is this one, not a whole one ({@code save-all}, a mod's). */
    boolean together() {
        return together;
    }

    private void together(List<Realms.Realm> realms) {
        together = true;
        try {
            host.realms.game.world.save(false, null); // the players' files first (Host.saving)
            for (Realms.Realm realm : realms) {
                if (realm != host.realms.game) {
                    SaveOrder saves = realm.saves;
                    saves.before(realm.world, true);
                    realm.world.getChunkSource().save(false, null);
                    saves.after(realm.world);
                    realm.world.savedDataStorage.save();
                }
            }
        } finally {
            together = false;
        }
    }

    /** The next changed chunk, of one world after another. */
    private void one(List<Realms.Realm> realms) {
        for (int i = 0; i < realms.size(); i++) {
            Realms.Realm realm = realms.get(turn++ % realms.size());
            if (realm.saves.next(realm.world)) {
                return;
            }
        }
    }
}
