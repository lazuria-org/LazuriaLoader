package lazuria.multiplayer.rules;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * The chat lines a guest's own copy of a mod's screen says (rule {@code menus.screen-lines}). The host's copy runs the
 * same click and says it to the guest, and its line is the true one: the guest's copy may not know what the host has.
 * So the guest's own waits a while: a line of the host's takes its place, and it is shown when none came, as for a
 * screen the host keeps no copy of. One guest's, by its client's ticks.
 */
public final class HeldLines {
    /** Two seconds: a host's answer over a slow line comes within. */
    static final int WAITS = 40;
    private final Deque<String> lines = new ArrayDeque<>();
    private final Deque<Integer> since = new ArrayDeque<>();

    /** The guest's own screen says it. */
    public void said(String line, int tick) {
        lines.add(line);
        since.add(tick);
    }

    /** A line came from the host: the one waiting that says the same goes, else the oldest; none for what players say. */
    public void heard(String line) {
        if (lines.isEmpty() || line.startsWith("<") || line.startsWith("\u00a7e")) {
            return;
        }
        int at = Math.max(0, new ArrayList<>(lines).indexOf(line));
        List<String> left = new ArrayList<>(lines);
        List<Integer> when = new ArrayList<>(since);
        left.remove(at);
        when.remove(at);
        clear();
        lines.addAll(left);
        since.addAll(when);
    }

    /** Those no line of the host's took the place of in time, to be shown now. */
    public List<String> due(int tick) {
        List<String> out = new ArrayList<>();
        while (!since.isEmpty() && tick - since.peek() >= WAITS) {
            since.poll();
            out.add(lines.poll());
        }
        return out;
    }

    public void clear() {
        lines.clear();
        since.clear();
    }
}
