package lazuli.loader.accept.guest;

import java.lang.reflect.InvocationTargetException;
import java.nio.file.Path;
import java.nio.file.Paths;
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.impl.launch.FabricLauncherBase;
import net.fabricmc.loader.impl.launch.knot.Knot;

/**
 * Boots a headless guest the way {@code Launch client} boots a client ({@code GuestBoot GAME_DIR}): the launch
 * entry's name choice, then Knot for the client side, then {@link AcceptGuest} through the game class loader in
 * place of the game's own main, which needs a window. The driver comes remapped to each runtime namespace
 * ({@code accept.driver.clientOfficial}, {@code accept.driver.intermediary}); the one the choice runs under joins
 * the game's class path.
 */
public final class GuestBoot {
    private GuestBoot() {
    }

    public static void main(String[] args) throws Throwable {
        Path dir = Paths.get(args[0]).toAbsolutePath().normalize();
        lazuli.loader.launch.Launch.prepare(dir, false);
        String names = System.getProperty("fabric.runtimeMappingNamespace", "intermediary");
        System.out.println("GUEST runs under " + names + " names");
        ClassLoader loader = new Knot(EnvType.CLIENT).init(new String[] {"--gameDir", dir.toString()});
        FabricLauncherBase.getLauncher().addToClassPath(Paths.get(System.getProperty("accept.driver." + names)));
        Thread.currentThread().setContextClassLoader(loader);
        try {
            loader.loadClass("lazuli.loader.accept.guest.AcceptGuest").getMethod("main", String[].class)
                    .invoke(null, (Object) new String[0]);
        } catch (InvocationTargetException error) {
            throw error.getCause();
        }
    }
}
