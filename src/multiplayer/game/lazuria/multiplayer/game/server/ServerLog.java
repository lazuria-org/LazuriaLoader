package lazuria.multiplayer.game.server;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.text.SimpleDateFormat;
import java.util.Date;

/** {@code server.log} of a dedicated host, in the official server's line format. */
public final class ServerLog {
    private ServerLog() {
    }

    static void write(Path gameDir, lazuria.api.Severity level, String message) {
        String line = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date()) + " [" + level + "] " + message + "\n";
        try {
            Files.write(gameDir.resolve("server.log"), line.getBytes(StandardCharsets.UTF_8), StandardOpenOption.CREATE,
                    StandardOpenOption.APPEND);
        } catch (IOException error) {
            System.out.println("[host] cannot write server.log: " + error);
        }
    }

    /** An error with its stack trace, for the log. */
    public static String stack(Throwable error) {
        java.io.StringWriter out = new java.io.StringWriter();
        error.printStackTrace(new java.io.PrintWriter(out));
        return out.toString();
    }
}
