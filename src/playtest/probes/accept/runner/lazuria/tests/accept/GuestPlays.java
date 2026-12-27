package lazuria.tests.accept;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The plays of two guests that single player has no original of ({@code guests125 --play=machines|death|far CASE...}):
 * the blocks, or the items, the named cases use, with the mods and the original's configuration of the first.
 * {@code machines}: two guests at each block that holds items ({@code guest/together/MachinesPlay}). {@code death}: a
 * guest dies with the items and picks them up ({@code guest/together/DeathPlay}). {@code far}: a guest is
 * placed far off and comes back, beside one that stayed ({@code guest/together/FarPlay}). A play fails when a line of it says
 * {@code PLAY FAIL}, or it does not come to its end.
 */
final class GuestPlays {
    private GuestPlays() {
    }

    static void play(Guests125 runner, String kind, List<Path> cases, Path dir) throws Exception {
        Path original = runner.original(cases.get(0));
        List<String> properties = new ArrayList<>(List.of("-Daccept.play=" + kind, "-Daccept.scenario=", "-Daccept.trace=",
                "-Daccept.guests=2", "-Daccept.machines=" + String.join(",", fields(cases, "set")),
                "-Daccept.items=" + String.join(",", fields(cases, "give"))));
        List<String> guests = List.of("GuestA", "GuestB");
        Peer host = runner.play(dir, guests, Oracle125.mods(cases.get(0)), original.resolve("config"), properties);
        int failed = 0;
        int ok = 0;
        for (String line : host.logText().split("\n")) {
            if (line.startsWith("PLAY ")) {
                System.out.println("  " + line.substring(5));
                failed += line.startsWith("PLAY FAIL") ? 1 : 0;
                ok += line.startsWith("PLAY ok") ? 1 : 0;
            }
        }
        boolean over = host.logText().contains("TOGETHER done");
        System.out.println("guests125: " + kind + (over && failed == 0 && ok > 0 ? " HOLDS" : " FAILS") + ": " + ok
                + " ok, " + failed + " failures" + (over ? "" : ", not played to its end: " + host.log));
        if (!over || failed > 0 || ok == 0) {
            throw new IllegalStateException(kind + " does not hold: " + host.log);
        }
    }

    /** Each block the cases set ({@code id:meta}), or each stack their player gets ({@code id:damage*count}), once. */
    private static List<String> fields(List<Path> cases, String kind) throws IOException {
        Map<String, String> out = new LinkedHashMap<>();
        for (Path file : cases) {
            for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                String[] f = line.replaceAll(" #.*", "").trim().split("\\s+");
                if (!f[0].startsWith("@")) {
                    continue;
                }
                if (kind.equals("set") && f[1].equals("set") && Integer.parseInt(f[5]) > 0) {
                    out.put(f[5] + ":" + f[6], f[5] + ":" + f[6]);
                } else if (kind.equals("give") && List.of("give", "use", "put", "useitem", "cursor").contains(f[1])) {
                    String stack = f[f.length - 1];
                    boolean item = f[1].equals("use") ? f.length > 6 : f[1].equals("put") ? f.length > 6 : true;
                    if (item && !stack.equals("-") && !stack.equals("=")) {
                        String key = Bridge125Case.itemKey(stack);
                        out.putIfAbsent(key, key + "*" + Bridge125Case.count(stack));
                    }
                }
            }
        }
        return new ArrayList<>(out.values());
    }
}
