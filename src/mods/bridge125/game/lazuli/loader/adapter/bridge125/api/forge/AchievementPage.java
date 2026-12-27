package lazuli.loader.adapter.bridge125.api.forge;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.stat.achievement.AchievementStat;

/**
 * Forge 1.2.5's named page of achievements. The bridge keeps the pages mods register
 * ({@code MinecraftForge.registerAchievementPage}); Beta's achievements screen has one page and shows
 * no other.
 */
public class AchievementPage {
    private final String name;
    private final List<AchievementStat> achievements;

    public AchievementPage(String name, AchievementStat... achievements) {
        this.name = name;
        this.achievements = new ArrayList<>(Arrays.asList(achievements));
    }

    public String getName() {
        return name;
    }

    public List<AchievementStat> getAchievements() {
        return achievements;
    }
}
