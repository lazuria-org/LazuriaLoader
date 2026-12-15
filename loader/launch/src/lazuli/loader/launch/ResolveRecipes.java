package lazuli.loader.launch;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * What the recipe plan (loader/docs/RESOLVER.md, "Recipes") needs from the launch, handed over as system
 * properties: the loaded archives by ecosystem, to name each recipe's owner, and the mods {@code [recipes] first}
 * in {@code lazuria.toml} puts ahead of the ecosystem order.
 */
final class ResolveRecipes {
    /** {@code <ecosystem>=<absolute path>} per loaded archive, separated by the path separator. */
    static final String ARCHIVES = "lazuli.loader.resolve.archives";
    /** The mods whose recipes win a clash first, separated by spaces. */
    static final String FIRST = "lazuli.loader.resolve.recipes-first";

    private ResolveRecipes() {
    }

    static void carry(Path gameDir, Map<String, List<String>> ecosystems, Map<String, String> blocked)
            throws IOException {
        StringBuilder archives = new StringBuilder();
        ecosystems.forEach((ecosystem, list) -> list.stream().filter(a -> !blocked.containsKey(a)).forEach(a ->
                archives.append(archives.length() == 0 ? "" : File.pathSeparator).append(ecosystem).append('=')
                        .append(gameDir.resolve(a).toAbsolutePath().normalize())));
        System.setProperty(ARCHIVES, archives.toString());
        System.setProperty(FIRST, String.join(" ", ResolvePrefs.read(gameDir).recipesFirst));
    }
}
