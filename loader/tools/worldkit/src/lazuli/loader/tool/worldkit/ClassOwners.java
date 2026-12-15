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
 * win over jar-mods as a jar-mod agent lets them, Fabric's among them (a {@code mods/} archive Fabric runs is
 * host-owned, and listed in the same file order). A class the base game defines maps to {@code game},
 * or {@code game<FILE} when an archive replaces it. A class more than one archive ships maps to
 * {@code HOME<FILE}: its home is the largest of those archives (the first on a tie), so what the
 * class registers stays with the mod it belongs to, not with a small patch that replaces it or a
 * small mod that carries a copy of it, and the archive whose copy is loaded is named beside it. A {@code mods/}
 * archive's class also answers under {@link #ERA125}, where the 1.2.5 bridge may have moved it. Derived archives (remapped copies, merged
 * overlays) stand for archives already counted, so they are skipped.
 */
public final class ClassOwners {
    public static final String GAME = "game";
    /**
     * The package the 1.2.5 bridge moves a {@code mods/} archive's classes under when a classic mod has a class of
     * the same name (rule {@code classes.era125-namespace}): such a class runs as {@code era125.<name>}.
     */
    static final String ERA125 = "era125.";

    private ClassOwners() {
    }

    /**
     * @param isGameClass whether a dotted class name is a base-game class
     */
    public static Map<String, String> of(List<Archive> archives, Predicate<String> isGameClass) {
        List<Archive> ordered = new ArrayList<>();
        for (Archive a : archives) {
            if (a.origin() != Archive.Origin.DERIVED) {
                ordered.add(a);
            }
        }
        ordered.sort(Comparator.comparing((Archive a) -> a.origin() != Archive.Origin.JARMODS).thenComparingInt(Archive::order));
        Map<String, Integer> size = new java.util.HashMap<>();
        Map<String, List<String>> shipped = new TreeMap<>();
        for (Archive archive : ordered) {
            for (String entry : classes(archive)) {
                String name = entry.substring(0, entry.length() - 6).replace('/', '.');
                shipped.computeIfAbsent(name, k -> new ArrayList<>()).add(archive.fileName());
                if (archive.origin() == Archive.Origin.MODS) {
                    shipped.computeIfAbsent(ERA125 + name, k -> new ArrayList<>()).add(archive.fileName());
                }
                size.merge(archive.fileName(), 1, Integer::sum);
            }
        }
        Map<String, String> owners = new TreeMap<>();
        for (Map.Entry<String, List<String>> e : shipped.entrySet()) {
            List<String> by = e.getValue();
            String loaded = by.get(by.size() - 1);
            String home = by.get(0);
            for (String a : by) {
                if (size.get(a) > size.get(home)) {
                    home = a;
                }
            }
            home = isGameClass.test(e.getKey()) ? GAME : home;
            owners.put(e.getKey(), home.equals(loaded) ? loaded : home + "<" + loaded);
        }
        return owners;
    }

    /**
     * The class entries of an archive, those of the archives it nests in {@code META-INF/jars/} (a Fabric mod's
     * bundled modules, which Fabric loads as its own) among them.
     */
    static List<String> classes(Archive archive) {
        List<String> out = new ArrayList<>();
        for (String entry : archive.entries()) {
            if (entry.endsWith(".class") && !entry.startsWith("META-INF/")) {
                out.add(entry);
            } else if (entry.startsWith("META-INF/jars/") && entry.endsWith(".jar")) {
                try (java.util.zip.ZipInputStream zip = new java.util.zip.ZipInputStream(
                        new java.io.ByteArrayInputStream(archive.read(entry)))) {
                    for (java.util.zip.ZipEntry e; (e = zip.getNextEntry()) != null;) {
                        if (e.getName().endsWith(".class") && !e.getName().startsWith("META-INF/")) {
                            out.add(e.getName());
                        }
                    }
                } catch (java.io.IOException | RuntimeException error) {
                    // a nested archive that cannot be read adds no classes
                }
            }
        }
        return out;
    }

    /** The owning archive of a class name, {@code game} for an untouched base-game class, else {@code null}. */
    public static String owner(Map<String, String> owners, String className, Predicate<String> isGameClass) {
        String owner = owners.get(className);
        if (owner == null && isGameClass.test(className)) {
            return GAME;
        }
        return owner;
    }

    /** The mod an owner label stands for: the archive that brought the class, or {@code game}. */
    public static String mod(String owner) {
        return owner == null ? "unknown" : owner.contains("<") ? owner.substring(0, owner.indexOf('<')) : owner;
    }

    /** The archive whose copy of the class the game loads: the last one named in the label. */
    public static String loaded(String owner) {
        return owner == null ? "unknown" : owner.substring(owner.lastIndexOf('<') + 1);
    }
}
