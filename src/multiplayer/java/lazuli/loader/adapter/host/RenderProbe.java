package lazuli.loader.adapter.host;

import java.io.PrintWriter;
import java.io.StringWriter;
import lazuli.loader.spi.Diagnostics;
import lazuli.loader.spi.Severity;

/**
 * A diagnostic ({@code host.render-probe=on}, off by default): the game's tesselator refuses to begin
 * while it is drawing ("Already tesselating!"), which happens only when code that began drawing never
 * ended it (it threw midway, or it began again from inside). Each begin keeps where it was called
 * from; a begin while drawing logs both places, the first few times.
 */
final class RenderProbe {
    private static final int REPORTS = 4;
    private final Diagnostics diagnostics;
    private Throwable open;
    private String openThread;
    private int reports;

    RenderProbe(Diagnostics diagnostics) {
        this.diagnostics = diagnostics;
    }

    synchronized void begin(boolean drawing) {
        Throwable here = new Throwable("begin");
        if (drawing && reports < REPORTS) {
            reports++;
            diagnostics.log(Severity.WARNING, "render probe: a tesselator begins while drawing, on "
                    + Thread.currentThread().getName() + "\n" + trace(here) + "drawing since, on " + openThread + "\n"
                    + (open == null ? "(no begin seen)" : trace(open)));
        }
        open = here;
        openThread = Thread.currentThread().getName();
    }

    synchronized void end() {
        open = null;
    }

    private static String trace(Throwable t) {
        StringWriter out = new StringWriter();
        t.printStackTrace(new PrintWriter(out));
        return out.toString();
    }
}
