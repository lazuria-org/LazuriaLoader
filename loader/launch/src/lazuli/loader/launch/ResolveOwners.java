package lazuli.loader.launch;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * The owners the plan knows before a game class loads, beside the mining rule (loader/docs/RESOLVER.md, "The plan
 * and the report"): with ModLoader and StationAPI installed, who draws the terrain and item textures, who decides a
 * contested recipe, and which achievements screen keeps its pages and which StationAPI mods' pages join it. What
 * only the running game finds goes to the launch's findings record instead ({@link ResolveLastLaunch}).
 */
final class ResolveOwners {
    /** The game's achievements screen and Shockah's page list, by their official names. */
    private static final String SCREEN = "xm";
    private static final String PAGES = "ACPage";
    private static final String STATION_PAGE =
            "net/modificationstation/stationapi/api/client/gui/screen/achievement/AchievementPage";

    private ResolveOwners() {
    }

    /** Adds the rules and the achievements screen's arrangement when ModLoader and StationAPI share the game. */
    static void ownersBeforeGame(Path gameDir, Resolve plan) throws IOException {
        if (!plan.ecosystems.containsKey("stationapi") || !plan.classOwners.containsKey("ModLoader")) {
            return;
        }
        plan.rules.add(new String[] {"textures", "StationAPI's atlas: each classic texture binder draws into the"
                + " sprite of its index, the classic indices past 255 get sprites of their own numbers"});
        plan.rules.add(new String[] {"recipes", "the recipe plan: of the recipes a grid or a furnace's stack matches,"
                + " the [recipes] first mods', then classic, then StationAPI, then 1.2.5; the game's keep their place"});
        if (!plan.classOwners.containsKey(SCREEN) || !plan.classOwners.containsKey(PAGES)) {
            return;
        }
        List<String> joining = new ArrayList<>();
        for (String archive : plan.ecosystems.get("stationapi")) {
            if (!plan.blocked.containsKey(archive) && adds(gameDir.resolve(archive))) {
                joining.add(archive);
            }
        }
        plan.conflicts.add(new String[] {"classes.achievements-owner", SCREEN, "classic stationapi",
            "a jar-mod's achievements screen pages through its own list, where StationAPI's screen mixin adds another",
            "the jar-mod's screen; StationAPI's mixin stays out and each StationAPI page joins its list"
                + (joining.isEmpty() ? "" : ": " + String.join(" ", joining))});
    }

    /** Whether a StationAPI mod makes achievement pages of its own: a class of it names StationAPI's page. */
    private static boolean adds(Path archive) throws IOException {
        try (ZipFile zip = new ZipFile(archive.toFile())) {
            for (Enumeration<? extends ZipEntry> e = zip.entries(); e.hasMoreElements();) {
                ZipEntry entry = e.nextElement();
                String name = entry.getName();
                if (name.endsWith(".class") && !name.startsWith("net/modificationstation/")
                        && Resolve.text(zip, entry).contains(STATION_PAGE)) {
                    return true;
                }
            }
        } catch (java.util.zip.ZipException unreadable) {
            return false;
        }
        return false;
    }
}
