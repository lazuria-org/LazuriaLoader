package lazuria.core.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import lazuria.api.Environment;
import lazuria.api.LoaderException;
import lazuria.api.Side;

/**
 * The host's environment with the two server files in front of its settings. A setting is, first
 * to last: the system property {@code lazuria.<key>} (a command-line override); the key in
 * {@code <gameDir>/lazuria.toml}; on a dedicated host, its vanilla key in
 * {@code <gameDir>/server.properties}; then {@code config/lazuria-loader.properties}. A setting
 * lives in one of the two server files: a dedicated host whose {@code lazuria.toml} sets a vanilla
 * key refuses to start and names both lines.
 */
public final class ConfiguredEnvironment implements Environment {
    private static volatile ConfiguredEnvironment active;
    private final Environment host;
    private final Map<String, String> values = new LinkedHashMap<>();
    private final ServerPropertiesFile server;
    public final lazuria.launch.network.FriendsNetwork friends;

    private ConfiguredEnvironment(Environment host, Map<String, TomlFile.Entry> toml, String tomlName) {
        this.host = host;
        String mode = System.getProperty("lazuria.host.mode");
        if (mode == null) {
            TomlFile.Entry entry = toml.get("host.mode");
            mode = entry != null ? entry.value : host.property("host.mode", "off");
        }
        boolean dedicated = host.side() == Side.CLIENT && mode.equals("dedicated");
        this.server = dedicated ? new ServerPropertiesFile(host.gameDir().resolve("server.properties")) : null;
        if (server != null) {
            for (Map.Entry<String, String> later : ConfigKeys.LATER_VANILLA.entrySet()) {
                int line = server.line(later.getKey());
                if (line > 0) {
                    throw new LoaderException("config.later", "server.properties:" + line + " sets " + later.getKey()
                            + ", which Beta's server does not have; set " + later.getValue() + " in " + tomlName);
                }
            }
        }
        StringBuilder owners = new StringBuilder();
        for (TomlFile.Entry entry : toml.values()) {
            String table = entry.key.contains(".") ? entry.key.substring(0, entry.key.indexOf('.')) : "";
            if (ConfigKeys.RESOLVER_TABLES.contains(table)) {
                continue;
            }
            if (ConfigKeys.OPEN_TABLES.contains(table)) {
                owners.append(owners.length() == 0 ? "" : ";").append(owner(entry, tomlName));
                continue;
            }
            ConfigKeys.Key key = ConfigKeys.byToml(entry.key);
            if (key == null) {
                throw new LoaderException("config.key", tomlName + ":" + entry.line + ": unknown key " + entry.key
                        + "; did you mean " + ConfigKeys.nearest(entry.key) + "?");
            }
            if (server != null && key.vanilla != null) {
                int line = server.line(key.vanilla);
                throw new LoaderException("config.both", tomlName + ":" + entry.line + " sets " + entry.key
                        + ", which a dedicated host reads from server.properties" + (line > 0 ? ":" + line : "")
                        + " (" + key.vanilla + "); keep it in one file");
            }
            values.put(key.loader, value(key, entry, tomlName));
        }
        if (owners.length() > 0) {
            values.put("commands.owners", owners.toString());
        }
        if (server != null) {
            for (ConfigKeys.Key key : ConfigKeys.all()) {
                if (key.vanilla != null) {
                    values.put(key.loader, server.get(key.vanilla));
                }
            }
        }
        friends = server != null && property("host.network-from-properties", "off").equals("on")
                ? lazuria.launch.network.FriendsNetwork.detect(server.get("lazuria-network"), property("host.bind", ""))
                : null;
    }

    /** Wraps the host's environment; the files are read once, here. Fails closed on any error. */
    public static ConfiguredEnvironment of(Environment host) {
        Path file = host.gameDir().resolve("lazuria.toml");
        Map<String, TomlFile.Entry> toml = new LinkedHashMap<>();
        if (Files.isRegularFile(file)) {
            try {
                toml = TomlFile.parse("lazuria.toml", new String(Files.readAllBytes(file), StandardCharsets.UTF_8))
                        .entries();
            } catch (IOException error) {
                throw new LoaderException("config.read", file + ": " + error, error);
            }
        }
        ConfiguredEnvironment env = new ConfiguredEnvironment(host, toml, "lazuria.toml");
        active = env;
        return env;
    }

    /** For tests: the same rules over given file contents. */
    public static ConfiguredEnvironment of(Environment host, String tomlText) {
        return new ConfiguredEnvironment(host, TomlFile.parse("lazuria.toml", tomlText).entries(), "lazuria.toml");
    }

    /** The environment the booted core uses, for code that runs before an adapter gets its context. */
    public static Environment active() {
        return active;
    }

    /** The dedicated host's {@code server.properties}, or {@code null} off a dedicated host. */
    public ServerPropertiesFile serverProperties() {
        return server;
    }

    private static String value(ConfigKeys.Key key, TomlFile.Entry entry, String file) {
        if ("host.allow-vanilla".equals(key.loader) && entry.type.equals("string") && entry.value.equals("auto")) {
            return "auto";
        }
        String expected = key.type.equals("on-off") ? "boolean" : key.type;
        if (!entry.type.equals(expected) && !(entry.type.equals("array of string") && entry.value.isEmpty()
                && expected.startsWith("array"))) {
            throw new LoaderException("config.type", entry.key + " in " + file + ":" + entry.line + " must be "
                    + (expected.equals("boolean") ? "true or false" : "a" + (expected.startsWith("i") ? "n " : " ")
                    + expected));
        }
        if (key.type.equals("on-off")) {
            return entry.value.equals("true") ? "on" : "off";
        }
        return entry.value;
    }

    private static String owner(TomlFile.Entry entry, String file) {
        String command = entry.key.substring(entry.key.indexOf('.') + 1);
        if (!entry.type.equals("string") || !entry.value.matches("minecraft|(mod|plugin):[A-Za-z0-9_.-]+")) {
            throw new LoaderException("config.owner", entry.key + " in " + file + ":" + entry.line
                    + " must be \"minecraft\", \"mod:<id>\" or \"plugin:<id>\"");
        }
        return command.toLowerCase() + "=" + entry.value;
    }

    @Override
    public String property(String key, String fallback) {
        if (friends != null && key.equals("host.bind")) return friends.bind;
        String value = System.getProperty("lazuria." + key);
        if (value != null) {
            return value;
        }
        value = values.get(key);
        return value != null ? value : host.property(key, System.getProperty(lazuria.launch.Resolve.DEFAULT + key, fallback));
    }

    @Override
    public String gameVersion() {
        return host.gameVersion();
    }

    @Override
    public Side side() {
        return host.side();
    }

    @Override
    public String host() {
        return host.host();
    }

    @Override
    public Path gameDir() {
        return host.gameDir();
    }

    @Override
    public Path modsDir() {
        return host.modsDir();
    }

    @Override
    public Path configDir() {
        return host.configDir();
    }

    @Override
    public Path cacheDir() {
        return host.cacheDir();
    }
}
