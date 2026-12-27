package lazuli.loader.core;

import java.io.IOException;
import lazuli.loader.core.report.Report;
import lazuli.loader.launch.NameMode;
import lazuli.loader.spi.Environment;
import lazuli.loader.spi.LoaderException;
import lazuli.loader.spi.Severity;
import lazuli.loader.spi.Side;

/** The boot check of the runtime namespace against the one the mod set asks for ({@link NameMode}). */
final class RuntimeNames {
    private RuntimeNames() {
    }

    /** A mismatch the player asked for explicitly is fatal; one from {@code auto} is a warning. */
    static void check(Environment environment, String running, Report report) throws IOException {
        boolean server = environment.side() == Side.SERVER;
        NameMode.Choice wanted = NameMode.choose(environment.gameDir(), server);
        report.line("names " + running + ", wanted " + wanted.namespace(server) + " (" + wanted.reason + ")");
        if (wanted.namespace(server).equals(running)) {
            return;
        }
        String message = "the mod set runs under " + wanted.namespace(server) + " names (" + wanted.reason
                + ") but the host runs " + running + "; start through lazuli.loader.launch.Launch";
        report.finding(wanted.explicit ? Severity.FATAL : Severity.WARNING, "names.mode", "core", NameMode.KEY,
                message);
        if (wanted.explicit) {
            report.write();
            throw new LoaderException("names.mode", message);
        }
    }
}
