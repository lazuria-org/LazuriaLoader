package lazuria.tests.accept;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import lazuria.tools.nullgl.NullGl;

/**
 * The mixed StationAPI acceptance scene: {@link MixedHost}'s scene with StationAPI and Stone Walls in place of
 * the Fabric mod, on the host and both guests, all in this JVM's Java (StationAPI needs 17 or later). StationAPI
 * numbers Stone Walls' blocks as the game starts; the host writes its id tables ({@code host.ids}) and the scene
 * gives by that number.
 *
 * <ol>
 *   <li>The host makes its world and the pad, and stops.
 *   <li>The host starts again with a trace of the pad's middle. GuestA joins, places a stone wall north of the
 *       pad's middle and another east, the ModLoader box west and the Forge charger south, puts 8 cobblestone in
 *       the box through its screen, resets the charger with the wrench, breaks the east wall with a pickaxe and
 *       picks its drop up, and sets it again a block south, as it stands where the wall was. The wall's number is above
 *       255, which the game's packets do not hold: the other guest gets it with the chunk, and again as it comes back.
 *   <li>GuestB joins then, gets the wall, the box and the charger as chunk data, and takes the cobblestone out
 *       of the box. It leaves, comes in again and opens the box once more: what it holds and what it sees stay.
 *   <li>Each guest's view is checked against the host's, as in {@link MixedHost}, and each guest's world shows
 *       the north wall, the box and the charger.
 * </ol>
 */
public final class StationHost {
    private static final int PICKAXE = 257;

    private StationHost() {
    }

    public static void main(Path root, String[] args) throws Exception {
        AcceptInputs in = new AcceptInputs(root);
        Path station = AcceptInputs.require(Path.of(AcceptInputs.env("LAZURIA_STATIONAPI",
                root.resolve("local/stationapi").toString())), "set LAZURIA_STATIONAPI to the folder of StationAPI's mods");
        List<Path> mods = jars(AcceptInputs.require(station.resolve("mods"), "put StationAPI and Stone Walls in "
                + station.resolve("mods")));
        List<Path> files = List.of(AcceptInputs.require(station.resolve("intermediary-upstream-b1.7.3-v2.jar"),
                "put Babric's mappings in " + station));
        Path run = root.resolve("target/loader/accept/station-run");
        MixedHost.delete(run);
        List<Path> classPath = new ArrayList<>(List.of(NullGl.write(NullGl.complete(in.headless, AcceptInputs.require(
                in.dep("lwjgl-2.9.3.jar"), "run: java build/Build.java fetch")), run.resolve("nullgl"))));
        classPath.addAll(jars(AcceptInputs.require(station.resolve("libs"), "put Babric's libraries in "
                + station.resolve("libs"))));
        Peer.Jvm jvm = new Peer.Jvm(Path.of(System.getProperty("java.home"), "bin", "java"), "-Xmx1536m",
                List.of("--add-opens", "java.base/java.net=ALL-UNNAMED"), classPath);
        // one host and two guests share the machine: the guests get the classic acceptance's heap
        Peer.Jvm guestJvm = new Peer.Jvm(jvm.java(), "-Xmx1g", jvm.flags(), classPath);
        FixtureBuild fixtures = new FixtureBuild(in, run.resolve("fixtures"));
        Peer world = new Peer("host-world", run.resolve("host"));
        Peer host = new Peer("host", run.resolve("host"));
        Peer a = new Peer(MixedHost.A, run.resolve("guest-a"));
        Peer b = new Peer(MixedHost.B, run.resolve("guest-b"));
        Peer again = new Peer(MixedHost.B, run.resolve("guest-b-again"));
        int port = MixedHost.freePort();
        for (Peer peer : List.of(host, a, b, again)) {
            peer.install(in, fixtures, mods, files);
        }
        host.writeFile("server.properties", "server-ip=127.0.0.1\nserver-port=" + port + "\nlevel-name=world\n"
                + "level-seed=" + MixedHost.SEED + "\nonline-mode=false\nspawn-monsters=false\nspawn-animals=false\n"
                + "view-distance=5\n");
        host.writeFile("ops.txt", MixedHost.A + "\n" + MixedHost.B + "\n");
        Path ids = host.dir.resolve("ids.txt");
        int[] p;
        int[] wall;
        try {
            world.start(in, jvm, List.of(), List.of("-Dlazuria.host.ids=" + ids), "lazuria.launch.Launch",
                    "host", "--gameDir", host.game.toString());
            p = MixedHost.padOf(world.await("LZFIX pad", 600));
            world.console("stop");
            world.waitFor(120);
            wall = wallId(ids);
            int x = p[0];
            int y = p[1];
            int z = p[2];
            String box = (x - 4) + "," + y + "," + (z - 4) + "," + (x + 4) + ",127," + (z + 4);
            a.writeFile("script.txt", String.join("\n", "300 hold " + wall[1], MixedHost.use(302, x, y, z - 1),
                    MixedHost.use(306, x + 1, y, z), "310 hold 201", MixedHost.use(312, x - 1, y, z), "320 hold 202",
                    MixedHost.use(322, x, y, z + 1), "340 hold 4", MixedHost.use(342, x - 1, y + 1, z),
                    "360 clickitem 4 0 0 first", "370 click 0 0 0", "380 close", "400 hold 1256",
                    MixedHost.use(402, x, y + 1, z + 1), "420 hold " + PICKAXE,
                    "430 dig " + (x + 1) + " " + (y + 1) + " " + z + " 1 60",
                    "700 hold " + wall[1], MixedHost.use(702, x + 1, y, z + 1), "1100 trace final", ""));
            b.writeFile("script.txt", String.join("\n", MixedHost.use(200, x - 1, y + 1, z), "220 click 0 0 0",
                    "230 clickempty last", "240 close", "400 trace final", ""));
            again.writeFile("script.txt", String.join("\n", MixedHost.use(200, x - 1, y + 1, z), "240 close",
                    "400 trace final", ""));
            host.start(in, jvm, List.of(), List.of("-Dlazuria.host.trace=" + host.dir.resolve("trace.txt"),
                    "-Dlazuria.host.trace-box=" + box, "-Dlazuria.host.trace-every=10"),
                    "lazuria.launch.Launch", "host", "--gameDir", host.game.toString());
            host.await("[host] Done: hosting", 300);
            host.await("LZFIX pad " + x + " " + y + " " + z, 120);
            Path connect = run.resolve("guest-b/connect");
            MixedHost.guest(in, guestJvm, fixtures, a, port, box, (x + 0.5) + "," + (z + 0.5), 1200,
                    List.of("-Daccept.collect=500"));
            MixedHost.guest(in, guestJvm, fixtures, b, port, box, (x + 3.5) + "," + (z - 2.5), 500,
                    List.of("-Daccept.connect=" + connect));
            a.await("GUEST stands at", 300);
            for (String give : List.of(wall[1] + " 3", "201 1", "202 1", "4 8", "1256 1", PICKAXE + " 1")) {
                host.console("give " + MixedHost.A + " " + give);
            }
            a.await("GUEST collected", 120);
            Files.writeString(connect, "");
            a.waitFor(300);
            b.waitFor(300);
            MixedHost.guest(in, guestJvm, fixtures, again, port, box, (x + 3.5) + "," + (z - 2.5), 500, List.of());
            again.waitFor(600);
            host.console("stop");
            host.waitFor(120);
        } finally {
            a.stop();
            b.stop();
            again.stop();
            world.stop();
            host.stop();
        }
        MixedHost check = new MixedHost(in, host.game.resolve("saves/world"), p);
        check(check, wall, host, a, b, again);
        if (!check.failures.isEmpty()) {
            throw new AssertionError("stationapi host acceptance, " + check.failures.size() + " failures (" + run
                    + "):\n  " + String.join("\n  ", check.failures));
        }
        System.out.println("stationapi host acceptance: PASS, Stone Walls block " + wall[0] + " item " + wall[1]
                + " (" + run + ")");
    }

    private static void check(MixedHost check, int[] wall, Peer host, Peer a, Peer b, Peer again) throws IOException {
        int[] p = check.pad;
        String log = host.logText();
        String plan = Files.readString(host.game.resolve("resolver-report.txt"));
        check.expect(plan.contains("\necosystem classic ") && plan.contains("\necosystem stationapi "),
                "the host's resolver plan has the classic mods and StationAPI: " + plan);
        check.expect(MixedHost.count(log, "LZFIX wrench reset") == 1, "the host ran Forge's use-first hook once: "
                + MixedHost.count(log, "LZFIX wrench reset"));
        check.expect(MixedHost.count(log, MixedHost.B + " [") >= 2 && !log.contains(" is left"), "GuestB came in twice, and"
                + " nothing an honest guest sent was left");
        check.expect(wall[0] > 255, "the wall's number is one the game's packets do not hold: " + wall[0]);
        List<String> stored = new ArrayList<>();
        Matcher item = Pattern.compile("LZFIX box item (\\S+) multiplayer false").matcher(log);
        while (item.find()) {
            stored.add(item.group(1));
        }
        check.expect(stored.equals(List.of("4x8", "empty")), "the host's box took GuestA's cobblestone and gave them"
                + " to GuestB: " + stored);
        List<TraceRecord> hostTrace = TraceRecord.read(host.dir.resolve("trace.txt"));
        for (Peer guest : List.of(a, b, again)) {
            String text = guest.logText();
            check.expect(text.contains("GUEST done") && !text.contains("GUEST crashed") && !text.contains("GUEST uncaught"),
                    guest.name + " played to its end: " + guest.log);
            check.view(hostTrace, guest);
            String seen = blocks(guest.dir.resolve("blocks.txt"), p[0] + " " + (p[1] + 1) + " " + (p[2] - 1), p[0] - 1
                    + " " + (p[1] + 1) + " " + p[2], p[0] + " " + (p[1] + 1) + " " + (p[2] + 1), (p[0] + 1) + " "
                    + (p[1] + 1) + " " + p[2], (p[0] + 1) + " " + (p[1] + 1) + " " + (p[2] + 1));
            check.expect(seen.equals(wall[0] + " 201 202 0 " + wall[0]), guest.name + " sees the north wall, the box, the"
                    + " charger, the east wall broken and set again south of there (ids " + wall[0] + " 201 202 0 " + wall[0]
                    + "): " + seen);
        }
        String ofA = MixedHost.finalInventory(hostTrace, a);
        List<String> stacks = List.of(ofA.split(" "));
        check.expect(stacks.stream().anyMatch(s -> s.endsWith("=" + wall[1] + ":0x1")), "GuestA placed two walls,"
                + " picked the broken one up and set it again: " + ofA);
        check.expect(stacks.stream().anyMatch(s -> s.endsWith("=1256:0x1")), "GuestA keeps its wrench: " + ofA);
        // a seed that fell from the grass about the pad may be picked up on the way
        check.expect(MixedHost.finalInventory(hostTrace, b).replaceAll("\\d+=295:0x\\d+", "").trim().equals("8=4:0x8"), "GuestB holds the 8 cobblestone it"
                + " took from the box: " + MixedHost.finalInventory(hostTrace, b));
    }

    /** The ids a guest's last view shows at the given places ({@code x y z}), space separated. */
    private static String blocks(Path file, String... places) throws IOException {
        List<String> out = new ArrayList<>();
        List<String> lines = Files.exists(file) ? Files.readAllLines(file) : List.of();
        for (String place : places) {
            out.add(lines.stream().filter(l -> l.startsWith(place + " ")).map(l -> l.split(" ")[3]).findFirst()
                    .orElse("?"));
        }
        return String.join(" ", out);
    }

    /**
     * The numbers StationAPI gave a Stone Walls block and its item, from the host's id tables: the item is the one
     * with the block's translation key.
     */
    private static int[] wallId(Path ids) throws IOException {
        String table = Files.readString(ids);
        Matcher block = Pattern.compile("(?m)^block (\\d+) com\\.slainlight\\.stonewall\\.\\S+$").matcher(table);
        if (!block.find()) {
            throw new IllegalStateException("the host's id tables name no Stone Walls block: " + ids);
        }
        Matcher key = Pattern.compile("(?m)^block-key " + block.group(1) + " (\\S+)$").matcher(table);
        Matcher item = key.find() ? Pattern.compile("(?m)^item-key (\\d+) " + Pattern.quote(key.group(1)) + "$")
                .matcher(table) : null;
        if (item == null || !item.find()) {
            throw new IllegalStateException("the host's id tables name no item for block " + block.group(1) + ": " + ids);
        }
        return new int[] {Integer.parseInt(block.group(1)), Integer.parseInt(item.group(1))};
    }

    private static List<Path> jars(Path dir) throws IOException {
        try (Stream<Path> files = Files.list(dir)) {
            return files.filter(f -> f.toString().endsWith(".jar")).sorted().toList();
        }
    }
}
