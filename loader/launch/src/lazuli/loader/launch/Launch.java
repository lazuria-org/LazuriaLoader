package lazuli.loader.launch;

import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * The launch entry of a lazuli-loader instance: sets the host's runtime namespace from
 * {@link NameMode}, then starts Fabric Loader's Knot for the side. Use it as the main class in
 * place of {@code KnotClient} or {@code KnotServer}: {@code Launch client|server [game args]}.
 * A host property set on the command line wins over the choice.
 */
public final class Launch {
    private Launch() {
    }

    public static void main(String[] args) throws Throwable {
        if (args.length == 0 || !(args[0].equals("client") || args[0].equals("server"))) {
            throw new IllegalArgumentException("usage: Launch client|server [game arguments]");
        }
        boolean server = args[0].equals("server");
        String[] game = new String[args.length - 1];
        System.arraycopy(args, 1, game, 0, game.length);
        prepare(gameDir(game), server);
        String knot = "net.fabricmc.loader.impl.launch.knot." + (server ? "KnotServer" : "KnotClient");
        try {
            Class.forName(knot).getMethod("main", String[].class).invoke(null, (Object) game);
        } catch (InvocationTargetException error) {
            throw error.getCause();
        }
    }

    /**
     * Sets {@code fabric.runtimeMappingNamespace} for the chosen mode, for official names the URL
     * class loader classic mods cast the game class loader to, and Fabric's package-access widening,
     * which game classes moved out of the default package need under intermediary names. Returns the
     * choice.
     */
    public static NameMode.Choice prepare(Path gameDir, boolean server) throws IOException {
        NameMode.Choice choice = NameMode.choose(gameDir, server);
        String namespace = choice.namespace(server);
        if (System.getProperty("fabric.runtimeMappingNamespace") == null && !namespace.equals(NameMode.INTERMEDIARY)) {
            System.setProperty("fabric.runtimeMappingNamespace", namespace);
        }
        if (choice.mode.equals(NameMode.OFFICIAL) && System.getProperty("fabric.loader.useCompatibilityClassLoader") == null) {
            System.setProperty("fabric.loader.useCompatibilityClassLoader", "true");
        }
        if (System.getProperty("fabric.fixPackageAccess") == null) {
            System.setProperty("fabric.fixPackageAccess", "true");
        }
        System.setProperty("lazuli.loader.launch.names", choice.mode + " (" + choice.reason + ")");
        return choice;
    }

    /** {@code --gameDir} from the game arguments, else the working directory. */
    static Path gameDir(String[] game) {
        for (int i = 0; i + 1 < game.length; i++) {
            if (game[i].equals("--gameDir")) {
                return Paths.get(game[i + 1]).toAbsolutePath().normalize();
            }
        }
        return Paths.get("").toAbsolutePath();
    }
}
