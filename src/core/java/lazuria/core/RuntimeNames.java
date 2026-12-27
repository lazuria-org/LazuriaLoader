package lazuria.core;

import java.io.IOException;
import lazuria.core.report.Report;
import lazuria.launch.NameMode;
import lazuria.api.Environment;
import lazuria.api.LoaderException;
import lazuria.api.Severity;
import lazuria.api.Side;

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
                + ") but the host runs " + running + "; start through lazuria.launch.Launch";
        report.finding(wanted.explicit ? Severity.FATAL : Severity.WARNING, "names.mode", "core", NameMode.KEY,
                message);
        if (wanted.explicit) {
            report.write();
            throw new LoaderException("names.mode", message);
        }
    }
}
