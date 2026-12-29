package lazuria.multiplayer.game.guest;

import java.io.File;
import java.util.Map;
import lazuria.multiplayer.modcode.GainedStats;
import net.minecraft.client.Session;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.stat.PlayerStats;
import net.minecraft.stat.Stat;
import net.minecraft.stat.achievement.AchievementStat;

/**
 * The game's statistics as a mod's code finds them while a guest is its player (rule {@code guest.own-statistics}): the
 * guest's own on this host. The client's hold those of whoever sits before it, so the Aether, which welcomes who has not
 * been there with a book and a parachute, welcomed a guest again at each tick, or never where the host's player had been.
 */
public final class GuestStats extends PlayerStats {
    private static final String TAG = "lazuria:stats";
    public final GainedStats gained = new GainedStats();
    private final Guest guest;

    /** {@code dir}: a folder without statistics of a player with no name; nothing is read or written there. */
    public GuestStats(Guest guest, File dir) {
        super(new Session("", ""), dir);
        this.guest = guest;
    }

    /** Mods' code beside the player's own ({@code player.incrementStat}). */
    @Override
    public void increment(Stat stat, int amount) {
        if (guest.player != null) {
            guest.player.incrementStat(stat, amount);
        }
    }

    /** As the client counts it: an achievement whose parent it has not is none yet. */
    void gain(Stat stat, int amount) {
        if (!(stat instanceof AchievementStat) || hasParentAchievement((AchievementStat) stat)) {
            gained.gain(stat.id, amount);
        }
    }

    @Override
    public boolean hasAchievement(AchievementStat achievement) {
        return achievement != null && gained.has(achievement.id); // Portal Gun asks for one it has not made
    }

    /** One the client counts by itself, as the game's first ("Taking Inventory"), is never told here: it holds back none. */
    @Override
    public boolean hasParentAchievement(AchievementStat achievement) {
        return achievement.parent == null || achievement.parent.local || hasAchievement(achievement.parent);
    }

    @Override
    public int get(Stat stat) {
        return stat == null ? 0 : gained.count(stat.id);
    }

    @Override
    public void save() {
        // in the guest's file, with the rest of it
    }

    @Override
    public void tick() {
        // no file of its own
    }

    /** The guest's file is written: nothing where the game has no mods, whose files stay the official server's. */
    public static void write(Guest guest, NbtCompound file) {
        if (guest.stats != null && guest.host.settings.modded && !guest.stats.gained.all().isEmpty()) {
            NbtCompound out = new NbtCompound();
            for (Map.Entry<Integer, Integer> each : guest.stats.gained.all().entrySet()) {
                out.putInt(each.getKey().toString(), each.getValue());
            }
            file.put(TAG, out);
        }
    }

    /** A guest joins: its own as its file ({@code null} for a new guest) has them. */
    public static void begins(Guest guest, NbtCompound file) {
        guest.stats = new GuestStats(guest, guest.host.settings.gameDir.toFile());
        if (file != null && file.contains(TAG)) {
            NbtCompound in = file.getCompound(TAG);
            for (Object each : in.getValues()) {
                String id = ((NbtElement) each).getName();
                guest.stats.gained.gain(Integer.parseInt(id), in.getInt(id));
            }
        }
    }
}
