package lazuli.loader.host.ornithe;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import lazuli.loader.core.Host;
import lazuli.loader.spi.Environment;
import lazuli.loader.spi.LoaderException;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.impl.launch.FabricLauncherBase;

/** The Ornithe host: Fabric Loader's Knot with the Calamus gen2 intermediary. */
final class OrnitheHost implements Host {
    private final Environment environment = new OrnitheEnvironment();

    @Override
    public Environment environment() {
        return environment;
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

    @Override
    public byte[] gameClassBytes(String runtimeName) {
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
