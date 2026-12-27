package lazuria.tests.accept.guest;

import java.lang.reflect.InvocationTargetException;
import java.nio.file.Path;
import java.nio.file.Paths;
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.impl.launch.FabricLauncherBase;
import net.fabricmc.loader.impl.launch.knot.Knot;

/**
 * Boots a dedicated host as {@code Launch host} does, with the test driver on the game's class path: the host then
 * finds the play its guests are part of ({@code lazuria.host.driver}). {@code HostBoot GAME_DIR}.
 */
public final class HostBoot {
    private HostBoot() {
    }

    public static void main(String[] args) throws Throwable {
        Path dir = Paths.get(args[0]).toAbsolutePath().normalize();
        System.setProperty("lazuria.host.mode", "dedicated");
        lazuria.launch.Launch.prepare(dir, false);
        String names = System.getProperty("fabric.runtimeMappingNamespace", "intermediary");
        ClassLoader loader = new Knot(EnvType.CLIENT).init(new String[] {"--gameDir", dir.toString()});
        FabricLauncherBase.getLauncher().addToClassPath(Paths.get(System.getProperty("accept.driver." + names)));
        Thread.currentThread().setContextClassLoader(loader);
        try {
            Class.forName("net.minecraft.client.Minecraft", false, loader); // boots the loader, which brings the host
            loader.loadClass("lazuria.multiplayer.game.server.DedicatedHost").getMethod("main", String[].class)
                    .invoke(null, (Object) new String[0]);
        } catch (InvocationTargetException error) {
            throw error.getCause();
        }
    }
}
