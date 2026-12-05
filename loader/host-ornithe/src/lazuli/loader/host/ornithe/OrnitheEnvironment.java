package lazuli.loader.host.ornithe;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import lazuli.loader.spi.Environment;
import lazuli.loader.spi.LoaderException;
import lazuli.loader.spi.Side;
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;

/** The environment Fabric Loader describes. */
final class OrnitheEnvironment implements Environment {
    private final FabricLoader fabric = FabricLoader.getInstance();
    private final Properties settings = new Properties();

    OrnitheEnvironment() {
        Path file = configDir().resolve("lazuli-loader.properties");
        if (Files.isRegularFile(file)) {
            try (InputStream in = Files.newInputStream(file)) {
                settings.load(in);
            } catch (IOException error) {
                throw new LoaderException("env.settings", file + ": " + error, error);
            }
        }
    }

    @Override
    public String gameVersion() {
        String explicit = System.getProperty("lazuli.loader.game");
        if (explicit != null) {
            return explicit;
        }
        String version = fabric.getModContainer("minecraft")
                .map(mod -> mod.getMetadata().getVersion().getFriendlyString()).orElse("");
        if (version.startsWith("1.0.0-beta.7.3")) {
            return "b1.7.3";
        }
        if (version.startsWith("1.2.5")) {
            return "1.2.5";
        }
        throw new LoaderException("env.game", "unsupported game version " + version);
    }

    @Override
    public Side side() {
        return fabric.getEnvironmentType() == EnvType.SERVER ? Side.SERVER : Side.CLIENT;
    }

    @Override
    public String host() {
        return "ornithe";
    }

    @Override
    public Path gameDir() {
        return fabric.getGameDir().toAbsolutePath().normalize();
    }

    @Override
    public Path modsDir() {
        return gameDir().resolve("mods");
    }

    @Override
    public Path configDir() {
        return fabric.getConfigDir().toAbsolutePath().normalize();
    }

    @Override
    public Path cacheDir() {
        return gameDir().resolve(".lazuli");
    }

    @Override
    public String property(String key, String fallback) {
        String value = System.getProperty("lazuli.loader." + key);
        return value != null ? value : settings.getProperty(key, fallback);
    }
}
