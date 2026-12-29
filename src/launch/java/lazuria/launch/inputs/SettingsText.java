package lazuria.launch.inputs;

import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** A Windows editor's UTF-8 mark belongs to the file, never the first setting, path or player name. */
public final class SettingsText {
    private SettingsText() {
    }

    public static String unmarked(String text) {
        return text.startsWith("\uFEFF") ? text.substring(1) : text;
    }

    public static List<String> lines(Path file) throws IOException {
        List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        if (!lines.isEmpty()) {
            lines.set(0, unmarked(lines.get(0)));
        }
        return lines;
    }

    /** An unmarked server.properties uses the original server's single-byte encoding. */
    public static String read(Path file, Charset fallback) throws IOException {
        byte[] bytes = Files.readAllBytes(file);
        if (bytes.length >= 3 && bytes[0] == (byte) 0xef && bytes[1] == (byte) 0xbb && bytes[2] == (byte) 0xbf) {
            return new String(bytes, 3, bytes.length - 3, StandardCharsets.UTF_8);
        }
        return new String(bytes, fallback);
    }
}
