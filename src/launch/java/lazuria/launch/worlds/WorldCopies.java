package lazuria.launch.worlds;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * What a world says itself of the mods installed in several ecosystems (docs/resolver/same-mod.md, "The same mod"):
 * {@value #FILE} in its folder, a line {@code <mod> <ecosystem>} for the copy of each that ran as it was last opened.
 * It is written at each open, once the plan is settled, and a world that has it is judged by it alone. Numbers and names
 * found in the blocks and stacks are guesses, and refused sound worlds: mods share numbers and get each other's.
 */
public final class WorldCopies {
    /** The file, in the world's folder. */
    public static final String FILE = "data/lazuria-copies.txt";
    /** This launch's copies, a line each, for the world opened later in the same game; empty when no mod is shared. */
    static final String COPIES = "lazuria.resolve.copies";
    private static final Set<String> FAMILIES = new HashSet<>(Arrays.asList("classic", "stationapi", "bridge-1.2.5"));
    private static final Set<String> SAID = new HashSet<>();

    private WorldCopies() {
    }

    public static void carry(Map<String, String> copies) {
        StringBuilder out = new StringBuilder();
        copies.forEach((mod, family) -> { // two versions of one Fabric mod are told apart by number, not ecosystem
            if (FAMILIES.contains(family)) {
                out.append(mod).append(' ').append(family).append('\n');
            }
        });
        System.setProperty(COPIES, out.toString());
    }

    /**
     * The game opens the world: its file becomes this launch's copies. A launch with no shared mod takes an older file
     * away, which would name copies that no longer ran. A world opens all the same when its file cannot be written.
     */
    public static void opened(File world) {
        String copies = System.getProperty(COPIES);
        if (copies == null) {
            return; // a game started without the plan
        }
        Path file = world.toPath().resolve(FILE);
        try {
            if (copies.isEmpty()) {
                Files.deleteIfExists(file);
                return;
            }
            Files.createDirectories(file.getParent());
            Path next = file.resolveSibling(file.getFileName() + ".new");
            Files.write(next, ("# the copy of each mod in several ecosystems that ran in this world as it was last opened"
                    + " (docs/resolver/same-mod.md)\n" + copies).getBytes(StandardCharsets.UTF_8));
            Files.move(next, file, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException error) {
            System.err.println("[lazuria-loader] " + file + " was not written: " + error);
        }
    }

    /**
     * Mod to ecosystem as the world's file says, or null for a world to judge by its content: with no file, or with one
     * that is broken or names a mod or an ecosystem not known here, which the log names.
     */
    public static Map<String, String> of(Path world, Set<String> mods) throws IOException {
        Path file = world.resolve(FILE);
        if (!Files.isRegularFile(file)) {
            return null;
        }
        Map<String, String> out = new TreeMap<>();
        String wrong = null;
        for (String line : new String(Files.readAllBytes(file), StandardCharsets.UTF_8).split("\r?\n")) {
            if (line.startsWith("#") || line.isEmpty()) {
                continue;
            }
            String[] f = line.split(" ");
            if (f.length != 2 || !mods.contains(f[0]) || !FAMILIES.contains(f[1]) || out.put(f[0], f[1]) != null) {
                wrong = line;
                break;
            }
        }
        if (wrong == null && !out.isEmpty()) {
            return out;
        }
        if (SAID.add(file.toString())) {
            System.err.println("[lazuria-loader] " + file + (wrong == null ? " names no mod" : ": the line \"" + wrong
                    + "\" is not understood") + "; the world is judged by its content");
        }
        return null;
    }
}
