package lazuria.fabric;

import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import lazuria.launch.inputs.AgentOptions;
import net.fabricmc.loader.impl.launch.FabricLauncherBase;

/**
 * Lets the game see the classes of the Java agents a player starts it with. An agent changes the game's classes to call its
 * own, and Knot keeps those from the game: Ears, which draws ears and tails that way, ended the game as the first player's
 * picture was made.
 */
final class AgentJars {
    private AgentJars() {
    }

    static void show() {
        for (Path jar : AgentOptions.jars(ManagementFactory.getRuntimeMXBean().getInputArguments())) {
            if (Files.isRegularFile(jar)) {
                FabricLauncherBase.getLauncher().addToClassPath(jar);
            }
        }
    }
}
