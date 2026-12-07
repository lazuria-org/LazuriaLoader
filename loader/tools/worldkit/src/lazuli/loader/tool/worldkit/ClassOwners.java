package lazuli.loader.tool.worldkit;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Predicate;
import lazuli.loader.spi.Archive;

/**
 * Which archive the game loads each class from, the way a jar-mod install resolves it: jar-mods in
 * install order, a later one replacing an earlier one's copy, then the {@code mods/} archives, which
 * win over jar-mods as a jar-mod agent lets them. A class the base game defines maps to {@code game},
 * or {@code game<FILE} when an archive replaces it. Derived archives (remapped copies, merged
 * overlays) and host-owned ones stand for archives already counted, so they are skipped.
 */
public final class ClassOwners {
    public static final String GAME = "game";

    private ClassOwners() {
    }

    /**
     * @param isGameClass whether a dotted class name is a base-game class
     */
    public static Map<String, String> of(List<Archive> archives, Predicate<String> isGameClass) {
        List<Archive> ordered = new ArrayList<>();
        for (Archive a : archives) {
            if (a.origin() == Archive.Origin.JARMODS || a.origin() == Archive.Origin.MODS) {
                ordered.add(a);
            }
        }
        ordered.sort(Comparator.comparing((Archive a) -> a.origin() == Archive.Origin.MODS).thenComparingInt(Archive::order));
        Map<String, String> owners = new TreeMap<>();
        for (Archive archive : ordered) {
            for (String entry : archive.entries()) {
                if (entry.endsWith(".class") && !entry.startsWith("META-INF/")) {
                    String name = entry.substring(0, entry.length() - 6).replace('/', '.');
                    owners.put(name, isGameClass.test(name) ? GAME + "<" + archive.fileName() : archive.fileName());
                }
            }
        }
        return owners;
    }

    /** The owning archive of a class name, {@code game} for an untouched base-game class, else {@code null}. */
    public static String owner(Map<String, String> owners, String className, Predicate<String> isGameClass) {
        String owner = owners.get(className);
        if (owner == null && isGameClass.test(className)) {
            return GAME;
        }
        return owner;
    }

    /** The mod an owner label stands for: the archive file name, or {@code game}. */
    public static String mod(String owner) {
        return owner == null ? "unknown" : owner.startsWith(GAME) ? GAME : owner;
    }
}
