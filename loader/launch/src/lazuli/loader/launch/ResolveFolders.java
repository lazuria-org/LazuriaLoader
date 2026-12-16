package lazuli.loader.launch;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Where each copy of a mod installed in several ecosystems keeps its files (loader/docs/RESOLVER.md, "The same mod",
 * rule {@code mods.copy-files}): each copy reads and writes its own, as if it were alone. A classic, StationAPI or
 * Fabric copy keeps them where it names them in the game folder, as it does alone. A 1.2.5 copy is a later build of
 * the classic one and names the same paths (both BuildCraft builds keep {@code buildcraft/config/buildcraft.cfg}),
 * so beside another copy it keeps them under {@value #ERA125}: the 1.2.5 bridge hands its classes that folder as the
 * game's ({@code Minecraft.getMinecraftDir()}, {@code mcDataDir}). A mod in one ecosystem has no such entry: a pack
 * alone keeps its files where they are.
 */
public final class ResolveFolders {
    static final String KIND = "mods.copy-files";
    /** The folder, in the game folder, a 1.2.5 copy keeps its files in beside another copy. */
    static final String ERA125 = "era125";
    /** The system property: the 1.2.5 copies' archives (absolute, separated by the path separator) given ERA125. */
    public static final String OWN = "lazuli.loader.resolve.own-folders";

    private ResolveFolders() {
    }

    /** One copy's files: its archive, its family and the folder its files are read from ({@code ""}: the game's). */
    static final class Copy {
        final String archive;
        final String family;
        final String folder;

        Copy(String archive, String family, String folder) {
            this.archive = archive;
            this.family = family;
            this.folder = folder;
        }

        /** The folder as the report names it. */
        String where() {
            return folder.isEmpty() ? "the game folder, as alone" : folder + "/ (as alone, its game folder)";
        }
    }

    /** Per mod with copies in several families, each copy's files, in the group's order. */
    static Map<String, List<Copy>> copyFolders(Map<String, List<ResolveModFiles>> groups) {
        Map<String, List<Copy>> out = new TreeMap<>();
        groups.forEach((mod, copies) -> {
            List<Copy> files = new ArrayList<>();
            for (ResolveModFiles copy : copies) {
                String family = ResolveMods.family(copy.ecosystem);
                files.add(new Copy(copy.archive, family, family.equals("bridge-1.2.5") ? ERA125 : ""));
            }
            out.put(mod, files);
        });
        return out;
    }

    /** The report's line of one copy. */
    static String line(String mod, Copy f) {
        return KIND + " " + mod + " " + f.archive + " (" + f.family + "): " + f.where();
    }

    /** Hands the plan's 1.2.5 copies that keep their files apart to the bridge ({@value #OWN}). */
    public static void carry(Path gameDir, Resolve plan) {
        carry(gameDir, plan.folders);
    }

    private static void carry(Path gameDir, Map<String, List<Copy>> folders) {
        StringBuilder value = new StringBuilder();
        folders.values().forEach(list -> list.stream().filter(f -> !f.folder.isEmpty()).forEach(f -> value
                .append(value.length() == 0 ? "" : java.io.File.pathSeparator)
                .append(gameDir.resolve(f.archive).toAbsolutePath().normalize())));
        if (value.length() > 0) {
            System.setProperty(OWN, value.toString());
        } else {
            System.clearProperty(OWN);
        }
    }
}
