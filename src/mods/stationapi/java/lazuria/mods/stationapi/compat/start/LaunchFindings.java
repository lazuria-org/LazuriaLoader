package lazuria.mods.stationapi.compat.start;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;

/**
 * Rule {@code resolve.launch-findings} (docs/resolver/README.md, "Schema"): a finding only the running game can
 * make (an id conflict, a classic number StationAPI's range does not reserve, a texture binder left undrawn, an
 * achievement page joined) goes to the log and to {@code resolver-findings.txt} beside the id record, which the
 * launch started under its plan's fingerprint. A dry run shows the file as the last launch's. Without the file
 * (a launch with one ecosystem) only the log has the line.
 */
public final class LaunchFindings {
    private LaunchFindings() {
    }

    /** Logs a finding and adds it to the launch's record. */
    public static synchronized void recordFinding(String line) {
        System.err.println("[lazuria-loader] " + line);
        String record = System.getProperty("lazuria.resolve.ids");
        if (record == null) {
            return;
        }
        Path file = Paths.get(record).resolveSibling("resolver-findings.txt");
        if (!Files.isRegularFile(file)) {
            return;
        }
        try {
            Files.write(file, (line.replace('\n', ' ') + "\n").getBytes(StandardCharsets.UTF_8),
                    StandardOpenOption.APPEND);
        } catch (IOException error) {
            throw new IllegalStateException("resolver-findings: " + error, error);
        }
    }
}
