package lazuria.tests.accept;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * What a log tells of mods' machines that threw in their tick on a host (rule {@code faults.tick-isolated}) and of mods'
 * blocks and entities that threw as a client drew them ({@code DrawFaultsPatch}, {@code ModelFaultsPatch}). The game goes on without them, which is for its
 * players' sake: to a play each is a failure.
 */
final class TickLines {
    /** The loader's own words ({@code TickFaults.MARK}, {@code DrawFaultsPatch.MARK}, {@code ModelFaultsPatch.MARK}): this program runs without its classes. */
    private static final List<String> MARKS = List.of(" failed in its tick, left out for 5 s at a time: ",
            " failed in what a guest did, left at that: ",
            " failed in what this player did, left at that: ",
            " could not be drawn, left out of its chunk's picture: ",
            " could not be drawn, left out for 5 s at a time: ");
    private final Map<Peer, Integer> read = new HashMap<>();

    static boolean tells(String line) {
        return MARKS.stream().anyMatch(line::contains);
    }

    /** Each such line of the logs since the last look, with its stack. */
    List<String> next(Peer... peers) throws IOException {
        List<String> out = new ArrayList<>();
        for (Peer peer : peers) {
            String[] lines = peer.logText().split("\n");
            for (int i = Math.min(read.getOrDefault(peer, 0), lines.length); i < lines.length; i++) {
                if (tells(lines[i])) {
                    out.add("fault: " + peer.name + ": " + withStack(lines, i));
                }
            }
            read.put(peer, lines.length);
        }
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
