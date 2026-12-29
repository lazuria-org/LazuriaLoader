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
 * The plays of two guests that single player has no original of ({@code guests125 --play=machines|death|far|watched|keys|trade|stuck|thaumcraft CASE...}):
 * the blocks, or the items, the named cases use, with the mods and the original's configuration of the first.
 * {@code machines}: two guests at each block that holds items ({@code guest/together/MachinesPlay}). {@code death}: a
 * guest dies with the items and picks them up ({@code guest/together/DeathPlay}). {@code far}: a guest is
 * placed far off and comes back, beside one that stayed ({@code guest/together/FarPlay}). {@code watched}: what one
 * guest clicks and types on RedPower's screens, the other sees ({@code guest/together/WatchedPlay}). {@code placed}: a
 * guest places every block with a block entity by hand and opens it ({@code guest/together/PlacedPlay}). {@code broken}:
 * a guest digs out each block as another stands by ({@code guest/together/BreakPlay}). {@code leave}: a guest's line is
 * cut with a stack in every place it can be, then the host stops so ({@code guest/together/LeavePlay}). {@code thaumcraft}:
 * what is each player's own in Thaumcraft, and what is the world's ({@code guest/together/ThaumPlay}). {@code timers}:
 * what a guest sets on the screens of Beta's RedPower ({@code guest/together/TimersPlay}). A play fails when a line of it says
 * {@code PLAY FAIL}, or it does not come to its end.
 *
 * <p>A pack keeps its own numbers: the configuration of a case's original is laid over the game only where the 1.2.5 mods
 * play alone. Over a pack it gave Forestry's soil the number of the Aether's flower, and each such block of Beta's was
 * missing from the play. What a play names by the original's numbers it finds by name ({@code PackPlay.beside}), and one
 * where a mod takes another's number, beyond those the pack says itself, fails.
 */
final class GuestPlays {
    private GuestPlays() {
    }

    static void play(Guests125 runner, String kind, List<Path> cases, Path dir) throws Exception {
        Path original = runner.original(cases.get(0));
        List<String> properties = new ArrayList<>(List.of("-Daccept.play=" + kind, "-Daccept.scenario=", "-Daccept.trace=",
                "-Daccept.guests=" + (kind.equals("gifts") ? 3 : 2), "-Daccept.machines=" + (runner.all ? "all" : String.join(",", fields(cases, "set"))),
                "-Daccept.items=" + String.join(",", fields(cases, "give"))));
        if (kind.equals("placed") || kind.equals("thaumcraft") || Oracle125.betaOnly(cases.get(0))) {
            properties.add("-Dlazuria.bridge125.beta-only=on"); // what people can have, as they play the pack
        }
        List<String> guests = kind.equals("gifts") ? List.of("GuestA", "GuestB", "GuestC") : List.of("GuestA", "GuestB");
        boolean pack = !OracleBase.fromEnvironment().tag.isEmpty();
        if (pack) {
            properties.add("-Daccept.original=" + original.resolve("config"));
            properties.add("-Daccept.case=" + String.join(":", cases.stream().map(Path::toString).toList()));
        }
        boolean leaves = List.of("leave", "evening").contains(kind); // its host stops and is started again
        if (leaves) {
            properties.add("-Daccept.kept=" + dir.resolveSibling("leave.kept"));
        }
        boolean again = leaves || List.of("thaumcraft", "trunk", "enchant", "charm", "timers", "journey", "fallen", "gifts", "stroke").contains(kind) && !runner.lan; // and once more on the world it saved
        Peer host = runner.play(dir, guests, Oracle125.mods(cases.get(0)),
                pack ? dir.resolve("no-config") : original.resolve("config"), properties,
                again ? List.of("-Daccept.again=true") : null);
        int failed = 0;
        int ok = 0;
        String first = again ? Files.readString(host.log.resolveSibling("host-first.log"),
                java.nio.charset.StandardCharsets.ISO_8859_1) : "";
        for (int time = 1; again && time < Guests125.RESTARTS; time++) {
            first += Files.readString(host.log.resolveSibling("host-again" + time + ".log"),
                    java.nio.charset.StandardCharsets.ISO_8859_1);
        }
        for (String line : (first + host.logText()).split("\n")) {
            // a screen whose item went away may fail as it closes, which must not reach the guest
            if (!kind.equals("death") && line.contains("] the screen ") && line.contains(" failed on the host ")) {
                System.out.println("  FAIL " + line);
                failed++;
            }
            if (line.startsWith("PLAY ")) {
                System.out.println("  " + line.substring(5));
                failed += line.startsWith("PLAY FAIL") ? 1 : 0;
                ok += line.startsWith("PLAY ok") ? 1 : 0;
            }
        }
        List<Peer> all = new ArrayList<>(List.of(host));
        guests.forEach(name -> all.add(new Peer(name, dir.resolve(name))));
        for (Peer peer : all) {
            List<String> faults = new TickLines().next(peer);
            if (kind.equals("drawn")) { // a block and an entity no client can draw are there: each says so, and goes on
                boolean told = peer == host ? faults.isEmpty() : faults.size() == 2;
                System.out.println((told ? "  ok " : "  FAIL ") + peer.name + " tells of " + faults);
                failed += told ? 0 : 1;
                continue;
            }
            if (kind.equals("pictures")) { // Railcraft's own fault: its balancer was never finished
                faults.removeIf(fault -> fault.contains("RenderStructureBalancer"));
            }
            failed += faults.size();
            faults.forEach(fault -> System.out.println("  FAIL " + fault));
        }
        List<String> taken = taken(List.of(first + host.logText()));
        taken.forEach(line -> System.out.println("  " + line));
        failed += taken.size() - 1; // behind the count, a failure
        boolean over = host.logText().contains("TOGETHER done");
        System.out.println("guests125: " + kind + (over && failed == 0 && ok > 0 ? " HOLDS" : " FAILS") + ": " + ok
                + " ok, " + failed + " failures" + (over ? "" : ", not played to its end: " + host.log));
        if (!over || failed > 0 || ok == 0) {
            throw new IllegalStateException(kind + " does not hold: " + host.log);
        }
    }

    /**
     * Guests that play as they like in the pack alone ({@code guest/together/FreePlay}): the stock (an export's
     * {@code recipes.tsv}), the ticks, the chance's seed and how many guests. What either side threw is told too.
     */
    static void free(Guests125 runner, List<String> args, Path run) throws Exception {
        String seed = args.size() > 2 ? args.get(2) : "1";
        List<String> guests = List.of("GuestA", "GuestB", "GuestC", "GuestD", "GuestE", "GuestF", "GuestG",
                "GuestH").subList(0, args.size() > 3 ? Integer.parseInt(args.get(3)) : 3);
        Path dir = run.resolve("free-" + seed);
        List<String> properties = new ArrayList<>(List.of("-Daccept.play=free", "-Dlazuria.bridge125.beta-only=on", "-Daccept.scenario=", "-Daccept.trace=",
                "-Daccept.guests=" + guests.size(), "-Daccept.stock=" + Path.of(args.get(0)).toAbsolutePath(),
                "-Daccept.ticks=" + (args.size() > 1 ? args.get(1) : "6000"), "-Daccept.seed=" + seed,
                "-Daccept.kept=" + run.resolve("free-" + seed + ".kept")));
        String end = "";
        try {
            runner.play(dir, guests, List.of(), dir.resolve("no-config"), properties, List.of("-Daccept.again=true",
                    "-Daccept.ticks=600"));
        } catch (IllegalStateException error) {
            end = "FAIL not played to its end: " + error.getMessage();
        }
        List<String> found = new ArrayList<>(end.isEmpty() ? List.of() : List.of(end));
        List<Path> logs = new ArrayList<>();
        List<String> hosts = new ArrayList<>();
        for (String name : java.util.stream.Stream.concat(java.util.stream.Stream.of("host"), guests.stream()).toList()) {
            logs.add(dir.resolve(name).resolve(name + "-first.log"));
            logs.add(dir.resolve(name).resolve(name + ".log"));
        }
        for (Path log : logs) {
            if (!Files.exists(log)) {
                continue;
            }
            String name = log.getFileName().toString().replace(".log", "");
            Map<String, Integer> threw = new LinkedHashMap<>();
            String[] lines = Files.readString(log,
                    java.nio.charset.StandardCharsets.ISO_8859_1).split("\n");
            if (name.startsWith("host")) {
                hosts.add(String.join("\n", lines));
            }
            for (int i = 0; i < lines.length; i++) {
                if (lines[i].startsWith("PLAY ")) {
                    found.add(lines[i].substring(5));
                } else if (TickLines.tells(lines[i])) {
                    found.add("FAIL " + TickLines.withStack(lines, i));
                } else if (i + 1 < lines.length && lines[i + 1].startsWith("\tat ") && !lines[i].startsWith("\tat ")) {
                    threw.merge(lines[i].replaceAll("[0-9]+", "#") + " " + lines[i + 1].trim(), 1, Integer::sum);
                }
            }
            threw.forEach((what, times) -> found.add("threw on " + name + ", " + times + " times: " + what));
        }
        found.addAll(taken(hosts));
        found.forEach(line -> System.out.println("  " + line));
        long failed = found.stream().filter(line -> line.startsWith("FAIL")).count();
        System.out.println("guests125: free " + seed + (failed == 0 ? " HOLDS" : " FAILS") + ": " + failed + " findings");
        if (failed > 0) {
            throw new IllegalStateException("free play " + seed + " does not hold: " + dir);
        }
    }

    /** What the hosts' logs tell of numbers a mod took from another ({@code ids.replaced}): how many, and a failure. */
    private static List<String> taken(List<String> logs) throws IOException {
        java.util.Set<String> lines = new java.util.LinkedHashSet<>();
        for (String log : logs) {
            log.lines().filter(line -> line.contains("ids.replaced "))
                    .forEach(line -> lines.add(line.substring(line.indexOf("ids.replaced "))));
        }
        OracleBase pack = OracleBase.fromEnvironment();
        List<String> out = new ArrayList<>(List.of("ids.replaced: " + lines.size()));
        if (!pack.tag.isEmpty() && lines.size() > pack.replaced) {
            out.add("FAIL " + lines.size() + " numbers taken from another mod, the pack alone has " + pack.replaced
                    + "; the first: " + lines.iterator().next());
        }
        return out;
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
