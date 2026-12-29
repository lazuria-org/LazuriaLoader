package lazuria.mods.patches;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import java.util.TreeSet;
import lazuria.api.AdapterContext;
import lazuria.api.Severity;

/**
 * What a player or a server's owner chose for a mod where the mod itself gives no choice: {@code mod-options.properties} in
 * the game folder, a line each, {@code <mod>.<option>=<value>}. Without the file, or a line, the mod is as it was made.
 */
public final class ModOptions {
    public static final String FILE = "mod-options.properties";
    private final Properties lines = new Properties();
    private final AdapterContext context;
    private final String mod;

    private ModOptions(AdapterContext context, String mod) {
        this.context = context;
        this.mod = mod;
    }

    /** The options of one mod. A file that cannot be read is told of and counts as none. */
    public static ModOptions of(AdapterContext context, String mod) {
        ModOptions out = new ModOptions(context, mod);
        Path file = context.environment().gameDir().resolve(FILE);
        if (Files.isRegularFile(file)) {
            try (Reader in = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                out.lines.load(in);
            } catch (IOException | IllegalArgumentException error) {
                out.lines.clear();
                context.diagnostics().log(Severity.WARNING, FILE + " cannot be read, so every mod is as it was made: "
                        + error.getMessage());
            }
        }
        return out;
    }

    /** A whole number from {@code least} to {@code most}; anything else is told of, and the mod's own way stays. */
    public int number(String option, int least, int most, int own) {
        String value = take(option);
        if (value == null) {
            return own;
        }
        try {
            int number = Integer.parseInt(value);
            if (number >= least && number <= most) {
                return number;
            }
        } catch (NumberFormatException wrong) {
            // told of below
        }
        return wrong(option, value, least + " to " + most, own);
    }

    public boolean choice(String option, boolean own) {
        String value = take(option);
        return value == null || value.equals("true") || value.equals("false") ? value == null ? own : value.equals("true")
                : wrong(option, value, "true or false", own);
    }

    /** Tells of lines for this mod that name no option of it. Asked once all of them were read. */
    public void done() {
        for (String name : new TreeSet<>(lines.stringPropertyNames())) {
            if (name.startsWith(mod + ".")) {
                context.diagnostics().log(Severity.WARNING, FILE + ": there is no option " + name);
            }
        }
    }

    private String take(String option) {
        Object value = lines.remove(mod + "." + option);
        return value == null ? null : value.toString().trim();
    }

    private <T> T wrong(String option, String value, String wanted, T own) {
        context.diagnostics().log(Severity.WARNING, FILE + ": " + mod + "." + option + " is " + wanted + ", not \"" + value
                + "\"; the mod's own way stays");
        return own;
    }
}
