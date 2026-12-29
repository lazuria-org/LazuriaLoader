package lazuria.core.config;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Properties;

/**
 * {@code server.properties}, read as the official server reads it: {@link Properties} format; a
 * missing file is generated; a missing key gets the official default and the file is written back
 * ({@code store} with the comment "Minecraft server properties"), so admins and panels see every key.
 */
public final class ServerPropertiesFile {
    private final Path file;
    private final Properties properties = new Properties();
    private final List<String> lines;
    /** What the official server's log says about this file at start, if anything. */
    public final String notice;

    public ServerPropertiesFile(Path file) {
        this.file = file;
        String note = null;
        List<String> text = java.util.Collections.emptyList();
        if (Files.isRegularFile(file)) {
            try {
                String source = lazuria.launch.inputs.SettingsText.read(file, StandardCharsets.ISO_8859_1);
                properties.load(new java.io.StringReader(source));
                text = java.util.Arrays.asList(source.split("\r\n?|\n"));
            } catch (IOException | IllegalArgumentException error) {
                note = "Failed to load " + file + "; generating new properties file";
            }
        } else {
            note = file + " does not exist; generating new properties file";
        }
        this.lines = text;
        this.notice = note;
        boolean missing = note != null;
        for (ConfigKeys.Key key : ConfigKeys.all()) {
            if (key.vanilla != null && !properties.containsKey(key.vanilla)) {
                properties.setProperty(key.vanilla, key.vanillaDefault);
                missing = true;
            }
        }
        if (missing) {
            save();
        }
    }

    /** The folder the file is in: a dedicated host keeps its other files there too. */
    public Path folder() {
        return file.toAbsolutePath().getParent();
    }

    public String get(String vanillaKey) {
        return properties.getProperty(vanillaKey);
    }

    /** The 1-based line that sets the key, or 0 when the official default was written for it. */
    public int line(String vanillaKey) {
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i).trim();
            if (line.startsWith(vanillaKey) && line.substring(vanillaKey.length()).trim().matches("[=:].*")) {
                return i + 1;
            }
        }
        return 0;
    }

    /** {@code setBoolean} of the official server: set and write the whole file back. */
    public void set(String vanillaKey, String value) {
        properties.setProperty(vanillaKey, value);
        save();
    }

    private void save() {
        try (OutputStream out = Files.newOutputStream(file)) {
            properties.store(out, "Minecraft server properties");
        } catch (IOException error) {
            System.out.println("[lazuria-loader] failed to save " + file + ": " + error);
        }
    }

    public Path file() {
        return file;
    }
}
