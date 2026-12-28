package lazuria.tests.accept;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * What a host's log tells of mods' block entities and entities that threw in their tick (rule
 * {@code faults.tick-isolated}). The host goes on without them, which is for its players' sake: to a play each is a failure.
 */
final class TickLines {
    /** The host's own words, {@code TickFaults.MARK}: this program runs without its classes. */
    static final String MARK = " failed in its tick, left out for 5 s at a time: ";
    private int read;

    /** Each such line of the host's log since the last look, with its stack. */
    List<String> next(Peer host) throws IOException {
        String[] lines = host.logText().split("\n");
        List<String> out = new ArrayList<>();
        for (int i = Math.min(read, lines.length); i < lines.length; i++) {
            if (lines[i].contains(MARK)) {
                out.add("fault: " + withStack(lines, i));
            }
        }
        read = lines.length;
        return out;
    }

    /** The line and the frames under it. */
    static String withStack(String[] lines, int at) {
        StringBuilder out = new StringBuilder(lines[at]);
        for (int i = at + 1; i < lines.length && lines[i].startsWith("\tat "); i++) {
            out.append("\n    ").append(lines[i].trim());
        }
        return out.toString();
    }
}
