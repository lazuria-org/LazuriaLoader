package lazuria.launch;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The jar-mods of a game folder in the order they go into the game, a later one over an earlier: the archives
 * {@value #LIST} names when the player wrote one, else those the plan found in {@code mods/} ({@link JarModOrder}),
 * carried to the later parts in a system property.
 */
public final class JarMods {
    public static final String LIST = "jarmods.list";
    /** The folder the plan was made for, then each jar-mod it found, one a line. */
    static final String FOUND = "lazuria.jarmods.found";

    private JarMods() {
    }

    /** The jar-mods, relative to the game folder. */
    public static List<String> of(Path gameDir) throws IOException {
        if (listed(gameDir)) {
            return entries(gameDir);
        }
        List<String> found = Arrays.asList(System.getProperty(FOUND, "").split("\n"));
        return found.get(0).equals(key(gameDir)) ? new ArrayList<>(found.subList(1, found.size())) : new ArrayList<>();
    }

    /** Whether the player wrote the order down: then nothing is looked for. */
    static boolean listed(Path gameDir) {
        return Files.isRegularFile(gameDir.resolve(LIST));
    }

    static void carry(Path gameDir, List<String> found) {
        List<String> lines = new ArrayList<>(found);
        lines.add(0, key(gameDir));
        System.setProperty(FOUND, String.join("\n", lines));
    }

    private static List<String> entries(Path gameDir) throws IOException {
        List<String> out = new ArrayList<>();
        for (String line : lazuria.launch.inputs.SettingsText.lines(gameDir.resolve(LIST))) {
            String entry = line.trim();
            if (!entry.isEmpty() && !entry.startsWith("#")) {
                out.add(path(entry));
            }
        }
        return out;
    }

    /** The same archive in mods/ must have one name on a Windows host and on its guests. */
    static String path(String entry) {
        String name = entry.replace('\\', '/');
        while (name.startsWith("./")) {
            name = name.substring(2);
        }
        return name;
    }

    private static String key(Path gameDir) {
        return gameDir.toAbsolutePath().normalize().toString();
    }
}
