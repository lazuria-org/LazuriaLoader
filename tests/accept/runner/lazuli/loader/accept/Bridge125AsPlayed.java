package lazuli.loader.accept;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * An oracle case as a host's guest played it ({@link Bridge125Case}): each step at the tick the guest's script ran
 * it ({@code [proof] GuestA <tick> ...} in its log; a {@code set} and a {@code use} at their click, a {@code put}
 * at its click on the block's slot), from the case's tick 0 (the script's tick {@code 200 + LATER}), and the case
 * running on past the tick the guest left, when the host saves. The original plays it ({@link Oracle125#original})
 * with the guest's own timing, so the host's save compares with the original at the same moment: a slow consumer
 * (a stirling engine's 1600-tick coal) that still changes long after the case's last step changes alike in both.
 */
final class Bridge125AsPlayed {
    /** Ticks after the guest leaves that the host may still run before it saves (the guest's exit, the stop). */
    static final int SAVE_AFTER = 60;
    /** Ticks before the guest leaves from which the original must hold still up to {@link #SAVE_AFTER}. */
    static final int SAVE_BEFORE = 20;
    /** The replay's sample: finer than a case's, as the window is short. */
    static final int SAMPLE = 10;

    private Bridge125AsPlayed() {
    }

    /** The case's tick the guest left at: the script's last tick, from the case's tick 0. */
    static int left(Bridge125Case kase) {
        return kase.length() - 200;
    }

    /** The as-played case's text, from the case and the guest's log. */
    static List<String> text(Bridge125Case kase, List<String> guestLog) {
        List<String[]> proof = new ArrayList<>();
        String mark = "[proof] " + Bridge125Host.GUEST + " ";
        for (String line : guestLog) {
            if (line.startsWith(mark) && !line.contains(" trace ") && !line.contains(" failed: ")) {
                proof.add(line.substring(mark.length()).trim().split(" +"));
            }
        }
        int start = 200 + Bridge125Host.LATER;
        Map<Integer, List<String>> steps = new TreeMap<>();
        int next = 0;
        int last = 0;
        for (String[] s : kase.steps()) {
            int tick = 0;
            if (!s[1].equals("tp")) {
                boolean put = s[1].equals("put");
                while (next < proof.size() && !(put ? proof.get(next)[1].equals("clickat")
                        && proof.get(next)[2].equals("block") : proof.get(next)[1].equals("use"))) {
                    next++;
                }
                if (next == proof.size()) {
                    throw new IllegalStateException("the guest's log has no click for the case's step "
                            + String.join(" ", s));
                }
                tick = Integer.parseInt(proof.get(next++)[0]) - start;
            }
            last = Math.max(last, tick);
            String[] played = s.clone();
            played[0] = "@" + tick;
            steps.computeIfAbsent(tick, t -> new ArrayList<>()).add(String.join(" ", played));
        }
        List<String> out = new ArrayList<>();
        try {
            for (String line : Files.readAllLines(kase.file(), StandardCharsets.UTF_8)) {
                if (!line.startsWith("@") && !line.startsWith("ticks") && !line.startsWith("sample") && !line.isBlank()) {
                    out.add(line);
                }
            }
        } catch (IOException error) {
            throw new IllegalStateException(error);
        }
        out.add("sample " + SAMPLE);
        out.add("ticks " + (Math.max(left(kase), last) + SAVE_AFTER + SAMPLE));
        steps.values().forEach(out::addAll);
        return out;
    }

    /**
     * The original's trace of the case as the guest played it, played once per distinct timing (kept under the
     * oracle's traces as {@code <case>.as-played/<hash>}).
     */
    static Path original(AcceptInputs in, Bridge125Case kase, Path guestLog) throws Exception {
        List<String> text = text(kase, Files.readAllLines(guestLog, StandardCharsets.ISO_8859_1));
        String body = String.join("\n", text) + "\n";
        String hash = HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
                .digest(body.getBytes(StandardCharsets.UTF_8))).substring(0, 16);
        OracleInputs oracle = new OracleInputs(in);
        Path traces = oracle.home.resolve("traces/" + kase.name() + ".as-played/" + hash);
        Path played = traces.resolve(kase.name() + ".case");
        if (!Files.exists(traces.resolve("a.txt"))) {
            Files.createDirectories(traces);
            Files.writeString(played, body);
            System.out.println("bridge125 case: the original plays the case as the guest played it: " + played);
            Oracle125.original(in, oracle, played, Oracle125.mods(kase.file()), traces, "a");
        }
        return traces.resolve("a.txt");
    }
}
