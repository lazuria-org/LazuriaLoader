package lazuli.loader.adapter.bridge125.api.era;

import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.entity.mob.player.PlayerEntity;

/**
 * 1.2.5's player experience, which Beta has none of: a level, the share of the next level filled, and
 * the points gained in all, kept per player by the bridge while the game runs. Beta drops no experience
 * and draws no experience bar, so only a mod's own calls change it (EE2's Mind Stone stores and gives
 * it back). A player that has any is saved with it under 1.2.5's keys ({@code XpP}, {@code XpLevel},
 * {@code XpTotal}) and read back when the player loads ({@link EntityData}); a player without any saves as before.
 */
public final class Experience {
    private static final Map<PlayerEntity, Kept> KEPT = new WeakHashMap<>();

    /** A player's level, the share of its next level filled, and its points in all. */
    private static final class Kept {
        int level;
        float filled;
        int total;
    }

    private Experience() {
    }

    private static synchronized Kept of(PlayerEntity player) {
        return KEPT.computeIfAbsent(player, p -> new Kept());
    }

    /** Beta wrote the player's compound: its experience goes in beside, when it has any. */
    public static void written(PlayerEntity player, net.minecraft.nbt.NbtCompound nbt) {
        Kept kept;
        synchronized (Experience.class) {
            kept = KEPT.get(player);
        }
        if (kept != null && (kept.level != 0 || kept.filled != 0 || kept.total != 0)) {
            nbt.putFloat("XpP", kept.filled);
            nbt.putInt("XpLevel", kept.level);
            nbt.putInt("XpTotal", kept.total);
        }
    }

    /** Beta read the player's compound: its experience comes back with it. */
    public static void read(PlayerEntity player, net.minecraft.nbt.NbtCompound nbt) {
        if (nbt.contains("XpLevel")) {
            Kept kept = of(player);
            kept.filled = nbt.getFloat("XpP");
            kept.level = nbt.getInt("XpLevel");
            kept.total = nbt.getInt("XpTotal");
        }
    }

    /** 1.2.5's {@code experienceLevel}. */
    public static int level(PlayerEntity player) {
        return of(player).level;
    }

    public static void level(PlayerEntity player, int level) {
        of(player).level = level;
    }

    /** 1.2.5's {@code experience}: the share of the next level filled, from 0 to 1. */
    public static float progress(PlayerEntity player) {
        return of(player).filled;
    }

    public static void progress(PlayerEntity player, float filled) {
        of(player).filled = filled;
    }

    /** 1.2.5's {@code experienceTotal}. */
    public static int total(PlayerEntity player) {
        return of(player).total;
    }

    public static void total(PlayerEntity player, int total) {
        of(player).total = total;
    }

    /** 1.2.5's {@code xpBarCap()}: the points the player's next level takes, 7 and 3.5 more per level. */
    public static int nextLevel(PlayerEntity player) {
        return 7 + level(player) * 7 / 2;
    }

    public static int nextLevelSuper(PlayerEntity player) {
        return nextLevel(player);
    }

    /**
     * 1.2.5's {@code addExperience(points)}: the points count toward the player's score (Beta's) and the total (up
     * to the largest int), and fill the bar by their share of the next level; a full bar is a level up, and what
     * overflows carries into the next level's bar by that level's size.
     */
    public static void add(PlayerEntity player, int points) {
        if (player != null) {
            player.score += points;
        }
        Kept kept = of(player);
        int gained = Math.min(points, Integer.MAX_VALUE - kept.total);
        kept.total += gained;
        kept.filled += (float) gained / nextLevel(player);
        while (kept.filled >= 1.0F) {
            float over = (kept.filled - 1.0F) * nextLevel(player);
            kept.level++;
            kept.filled = over / nextLevel(player);
        }
    }

    public static void addSuper(PlayerEntity player, int points) {
        add(player, points);
    }

    /** 1.2.5's {@code removeExperience(levels)}: the level drops by that many, to 0 at least. */
    public static void removeLevels(PlayerEntity player, int levels) {
        Kept kept = of(player);
        kept.level = Math.max(0, kept.level - levels);
    }

    public static void removeLevelsSuper(PlayerEntity player, int levels) {
        removeLevels(player, levels);
    }
}
