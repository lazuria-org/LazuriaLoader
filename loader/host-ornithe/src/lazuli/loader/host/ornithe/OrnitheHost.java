package lazuli.loader.host.ornithe;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import lazuli.loader.core.archive.Jars;
import lazuli.loader.core.Host;
import lazuli.loader.spi.Environment;
import lazuli.loader.spi.LoaderException;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.impl.launch.FabricLauncherBase;

/** The Ornithe host: Fabric Loader's Knot with the Calamus gen2 intermediary. */
final class OrnitheHost implements Host {
    private final Environment environment = new OrnitheEnvironment();
    private Set<String> gameClasses;

    @Override
    public Environment environment() {
        return environment;
    }

    /** Mixin writes every class it transformed with COMPUTE_FRAMES; the hook patches apply in its pipeline. */
    @Override
    public boolean computesFrames() {
        return true;
    }

    /** Knot's Mixin transformer is wrapped so the {@code REPLACE} phase runs first ({@link ReplaceFirst}). */
    @Override
    public boolean replacesAtDefinition() {
        return true;
    }

    /** Whether a class, in runtime names, is one of the game's own. */
    boolean isGameClass(String runtimeName) {
        return gameClasses().contains(runtimeName);
    }

    @Override
    public String runtimeNamespace() {
        return FabricLoader.getInstance().getMappingResolver().getCurrentRuntimeNamespace();
    }

    @Override
    public ClassLoader loaderClassLoader() {
        return OrnitheHost.class.getClassLoader();
    }

    @Override
    public ClassLoader gameLoader() {
        return FabricLauncherBase.getLauncher().getTargetClassLoader();
    }

    @Override
    public InputStream intermediaryMappings() throws IOException {
        InputStream in = OrnitheHost.class.getClassLoader().getResourceAsStream("mappings/mappings.tiny");
        if (in == null) {
            throw new IOException("mappings/mappings.tiny is not on the class path");
        }
        return in;
    }

    /** Whether a runtime namespace is the side's official names ({@code clientOfficial}, {@code serverOfficial}). */
    static boolean official(String namespace) {
        return namespace.endsWith("Official") || namespace.equals("official");
    }

    /**
     * The game's own classes in the runtime namespace, from the list the build writes next to the
     * bridge mixin ({@code game-classes-<namespace>.txt}); loader and mod classes are not in it.
     */
    private synchronized Set<String> gameClasses() {
        if (gameClasses == null) {
            String list = "lazuli/loader/host/ornithe/game-classes-"
                    + (official(runtimeNamespace()) ? "official" : "intermediary") + ".txt";
            try (InputStream in = OrnitheHost.class.getClassLoader().getResourceAsStream(list)) {
                if (in == null) {
                    throw new LoaderException("host.game-classes", list + " is not in the loader archive");
                }
                gameClasses = new HashSet<>(Arrays.asList(new String(Jars.drain(in), StandardCharsets.UTF_8)
                        .split("\n")));
            } catch (IOException error) {
                throw new LoaderException("host.game-classes", list + ": " + error, error);
            }
        }
        return gameClasses;
    }

    /** {@inheritDoc} Only the game's own classes: {@code null} for loader, library and mod classes. */
    @Override
    public byte[] gameClassBytes(String runtimeName) {
        if (!gameClasses().contains(runtimeName)) {
            return null;
        }
        try {
            return FabricLauncherBase.getLauncher().getClassByteArray(runtimeName.replace('/', '.'), false);
        } catch (IOException error) {
            throw new LoaderException("host.class-bytes", runtimeName + ": " + error, error);
        }
    }

    @Override
    public void addToClassPath(Path archive) {
        FabricLauncherBase.getLauncher().addToClassPath(archive);
    }
}
