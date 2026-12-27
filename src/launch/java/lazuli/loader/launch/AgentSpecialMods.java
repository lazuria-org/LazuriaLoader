package lazuli.loader.launch;

import java.io.IOException;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.jar.JarFile;

/**
 * JarModAgent's special archives. Before it bootstraps a {@code mods/} archive, the agent asks its
 * own {@code SpecialPatcher.handleSpecialMod} whether the archive is one it starts itself (an agent
 * archive it runs as a class-file transformer, outside the class path the other archives join).
 * This step asks the player's JarModAgent the same question, so every archive it claims is
 * withheld from Fabric for the {@code jarmodagent} adapter, which starts it as the agent does.
 * With no JarModAgent archive in the game directory, it does nothing.
 */
final class AgentSpecialMods implements PreDiscovery {
    static final String OWNER = "jarmodagent-special";
    private static final String PATCHER = "farn.jarmodagent.SpecialPatcher";

    @Override
    public void prepare(Plan plan) throws IOException {
        Path agent = agentJar(plan.gameDir());
        if (agent == null) {
            return;
        }
        try (URLClassLoader loader = new URLClassLoader(new URL[] {agent.toUri().toURL()}, null)) {
            Method special;
            try {
                special = loader.loadClass(PATCHER).getMethod("handleSpecialMod", JarFile.class);
            } catch (ReflectiveOperationException | LinkageError absent) {
                return;
            }
            for (Path archive : plan.mods()) {
                try (JarFile jar = new JarFile(archive.toFile())) {
                    if (Boolean.TRUE.equals(special.invoke(null, jar))) {
                        plan.withhold(archive, OWNER);
                    }
                } catch (ReflectiveOperationException | IOException error) {
                    System.out.println("[lazuli-loader] " + archive.getFileName() + ": not checked for JarModAgent ("
                            + error + ")");
                }
            }
        }
    }

    /** The {@code lazuli.loader.jarmodagent.jar} setting, else the one {@code JarModAgent*.jar} in the game directory. */
    static Path agentJar(Path gameDir) throws IOException {
        String setting = System.getProperty("lazuli.loader.jarmodagent.jar");
        if (setting != null) {
            Path explicit = gameDir.resolve(setting).normalize();
            return Files.isRegularFile(explicit) ? explicit : null;
        }
        List<Path> found = new ArrayList<>();
        if (Files.isDirectory(gameDir)) {
            try (DirectoryStream<Path> stream = Files.newDirectoryStream(gameDir, "JarModAgent*.jar")) {
                for (Path p : stream) {
                    found.add(p);
                }
            }
        }
        return found.size() == 1 ? found.get(0) : null;
    }
}
