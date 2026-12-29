package lazuria.launch;

import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * The launch entry of a lazuria-loader instance: sets the host's runtime namespace from
 * {@link NameMode}, then starts Fabric Loader's Knot for the side. Use it as the main class in
 * place of {@code KnotClient} or {@code KnotServer}: {@code Launch client|server [game args]}.
 * A host property set on the command line wins over the choice. {@code Launch resolve} writes the
 * resolver's plan for a game folder and starts nothing ({@link Resolve}).
 */
public final class Launch {
    private Launch() {
    }

    public static void main(String[] args) throws Throwable {
        if (args.length > 0 && args[0].equals("resolve")) {
            ResolveLines.resolve(args);
            return;
        }
        if (args.length > 0 && args[0].equals("host")) {
            host(args);
            return;
        }
        if (args.length == 0 || !(args[0].equals("client") || args[0].equals("server"))) {
            throw new IllegalArgumentException("usage: Launch client|server|host [game arguments] | resolve [--dry-run] [--server] --gameDir DIR");
        }
        boolean server = args[0].equals("server");
        String[] game = new String[args.length - 1];
        System.arraycopy(args, 1, game, 0, game.length);
        if (!ready(gameDir(game), server, !server)) {
            System.exit(1);
            return;
        }
        String knot = "net.fabricmc.loader.impl.launch.knot." + (server ? "KnotServer" : "KnotClient");
        try {
            Class.forName(knot).getMethod("main", String[].class).invoke(null, (Object) game);
        } catch (InvocationTargetException error) {
            throw error.getCause();
        }
    }

    /**
     * {@code Launch host [--gameDir DIR]}: the dedicated host, a client world with no window. Boots
     * Knot for the client side with {@code host.mode=dedicated}, then runs the host adapter's driver
     * through the game class loader. The class path needs a null-GL LWJGL ahead of the real one.
     */
    private static void host(String[] args) throws Throwable {
        String[] game = new String[args.length - 1];
        System.arraycopy(args, 1, game, 0, game.length);
        Path dir = gameDir(game);
        if (System.getProperty("lazuria.host.mode") == null) {
            System.setProperty("lazuria.host.mode", "dedicated");
        }
        lazuria.launch.screen.ServerScreen.open(dir);
        if (!ready(dir, false, false)) {
            System.exit(1);
            return;
        }
        System.out.println("[host] Loading " + System.getProperty(Resolve.COUNTED));
        try {
            Class<?> envType = Class.forName("net.fabricmc.api.EnvType");
            Class<?> knot = Class.forName("net.fabricmc.loader.impl.launch.knot.Knot");
            Object client = envType.getField("CLIENT").get(null);
            Object instance = knot.getConstructor(envType).newInstance(client);
            ClassLoader loader = (ClassLoader) knot.getMethod("init", String[].class).invoke(instance,
                    (Object) new String[] {"--gameDir", dir.toString()});
            Thread.currentThread().setContextClassLoader(loader);
            // the first game class boots the loader core, which puts the host classes on the class path
            Class.forName("net.minecraft.client.Minecraft", false, loader);
            loader.loadClass("lazuria.multiplayer.game.server.DedicatedHost").getMethod("main", String[].class)
                    .invoke(null, (Object) game);
        } catch (InvocationTargetException error) {
            throw error.getCause();
        }
    }

    /** Only the part before Knot belongs to our window. A host runs the client code without that window. */
    static boolean ready(Path dir, boolean server, boolean window) {
        try {
            prepare(dir, server);
            return true;
        } catch (IOException | RuntimeException error) {
            String reason = error.getMessage();
            if (reason == null || reason.trim().isEmpty()) {
                reason = error.toString();
            }
            System.err.println("[lazuria-loader] Cannot start the game in " + dir + ". " + reason);
            if (window) {
                GameScreen.notice("Cannot start the game", notice(reason));
            }
            return false;
        }
    }

    static String notice(String reason) {
        String first = reason.split("; (?=(?:mods|ids|bridge125)\\.)", 2)[0];
        if (first.length() > 350) {
            first = first.substring(0, 347) + "...";
        }
        return first.equals(reason) ? first : first + "\nSee the launch log for the full message.";
    }

    /**
     * Sets {@code fabric.runtimeMappingNamespace} for the chosen mode, for official names the URL
     * class loader classic mods cast the game class loader to, and Fabric's package-access widening,
     * which game classes moved out of the default package need under intermediary names. First the
     * pre-discovery steps ({@link PreDiscovery}) withhold the archives an adapter starts itself. Returns
     * the choice.
     */
    public static NameMode.Choice prepare(Path gameDir, boolean server) throws IOException {
        Resolve plan = Answers.plan(gameDir, server);
        String fingerprint = plan.write(gameDir);
        System.setProperty(Resolve.FINGERPRINT, fingerprint);
        System.setProperty(Resolve.AGREEMENT, plan.agreement());
        System.setProperty(Resolve.MODS, String.valueOf(!plan.ecosystems.isEmpty()));
        System.setProperty(Resolve.COUNTED, plan.counted());
        plan.warnings.forEach(line -> System.err.println("[lazuria-loader] " + line));
        plan.refuseIds(); // before the record moves: a refused start changes nothing the next one reads
        if (!plan.identity()) {
            System.setProperty(ResolveSettle.HOST_PLAN_PROPERTY, gameDir.resolve(ResolveSettle.HOST_PLAN).toString());
            ResolveMods.carry(plan.blocked(gameDir));
        }
        if (plan.ecosystems.size() > 1) {
            ResolveIds.setAside(gameDir);
            System.setProperty(ResolveIds.RECORD, gameDir.resolve(ResolveIds.RECORD_FILE).toString());
            System.setProperty(ResolveClaims.RECORD, gameDir.resolve(ResolveClaims.RECORD_FILE).toString());
            ResolveLastLaunch.stamp(gameDir, fingerprint);
            ResolveFolders.carry(gameDir, plan);
            ResolveRecipes.carry(gameDir, plan.ecosystems, plan.blocked);
            plan.claimed.forEach((kind, ranges) -> System.setProperty(ResolveReserved.CLAIMED + kind, ranges));
        }
        ResolveIds.carry(plan, server);
        ResolveSettle.record(gameDir, plan.copies());
        lazuria.launch.worlds.WorldCopies.carry(plan.copies());
        PreDiscovery.run(gameDir, server);
        NameMode.Choice choice = NameMode.choose(gameDir, server);
        String namespace = choice.namespace(server);
        if (System.getProperty("fabric.runtimeMappingNamespace") == null && !namespace.equals(NameMode.INTERMEDIARY)) {
            System.setProperty("fabric.runtimeMappingNamespace", namespace);
        }
        // some jar-mods cast the game class loader to URLClassLoader (OverrideAPI), under any names
        boolean jarMods = JarMods.listed(gameDir) || !JarMods.of(gameDir).isEmpty();
        if ((choice.mode.equals(NameMode.OFFICIAL) || jarMods)
                && System.getProperty("fabric.loader.useCompatibilityClassLoader") == null) {
            System.setProperty("fabric.loader.useCompatibilityClassLoader", "true");
        }
        if (System.getProperty("fabric.fixPackageAccess") == null) {
            System.setProperty("fabric.fixPackageAccess", "true");
        }
        System.setProperty("lazuria.launch.names", choice.mode + " (" + choice.reason + ")");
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
