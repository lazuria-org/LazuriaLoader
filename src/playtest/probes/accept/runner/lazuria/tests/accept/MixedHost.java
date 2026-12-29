package lazuria.tests.accept;

import java.io.IOException;
import java.lang.reflect.Method;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * The mixed-host acceptance scene. A dedicated host and two guests run the same mods: a Fabric block (200), a
 * ModLoader and ModLoaderMP box (201) with a block entity, a screen and an in-game tick hook that builds a stone
 * pad at the spawn, and a Forge 1.0.7 jar-mod charger (202) with a ticking block entity and a wrench (1256) that
 * Forge's use-first hook runs.
 *
 * <ol>
 *   <li>The host makes its world and the pad, and stops: the pad is saved, and the next start knows where it is.
 *   <li>The host starts again with a trace of the pad's middle, from its floor to the sky. GuestA joins, places
 *       the three blocks, puts 8 cobblestone in the box through its screen, resets the charger with the wrench and
 *       breaks the Fabric block, picking its drop up.
 *   <li>GuestB joins then, so the blocks and block entities reach it as chunk data, and takes the cobblestone out
 *       of the box through the same screen, while GuestA is still on.
 *   <li>Each guest's own view is checked against the host's at the same moment: the blocks, each block entity's
 *       save data and its own inventory; and the host's log shows the tick hook ran once a world tick with both
 *       guests on, the Forge hook once, and the box's contents as the guests moved them.
 * </ol>
 */
public final class MixedHost {
    static final long SEED = 42;
    static final String A = "GuestA";
    static final String B = "GuestB";
    final List<String> failures = new ArrayList<>();
    private final AcceptInputs in;
    private final Path world;
    final int[] pad;

    MixedHost(AcceptInputs in, Path world, int[] pad) {
        this.in = in;
        this.world = world;
        this.pad = pad;
    }

    public static void main(Path root, String[] args) throws Exception {
        AcceptInputs in = new AcceptInputs(root);
        List<String> names = args.length == 2 && args[0].equals("--names")
                ? List.of("-Dlazuria.runtime-names=" + args[1]) : List.of();
        Path run = root.resolve("target/loader/accept/run");
        delete(run);
        FixtureBuild fixtures = new FixtureBuild(in, run.resolve("fixtures"));
        Peer world = new Peer("host-world", run.resolve("host"));
        Peer host = new Peer("host", run.resolve("host"));
        Peer a = new Peer(A, run.resolve("guest-a"));
        Peer b = new Peer(B, run.resolve("guest-b"));
        int port = freePort();
        List<Path> fabric = List.of(fixtures.fabricMod);
        host.install(in, fixtures, fabric, List.of());
        host.writeFile("server.properties", "server-ip=127.0.0.1\nserver-port=" + port + "\nlevel-name=world\n"
                + "level-seed=" + SEED + "\nonline-mode=false\nspawn-monsters=false\nspawn-animals=false\n"
                + "view-distance=5\n");
        host.writeFile("ops.txt", A + "\n" + B + "\n");
        a.install(in, fixtures, fabric, List.of());
        b.install(in, fixtures, fabric, List.of());
        int[] p;
        try {
            world.start(in, in.java8(), List.of(), names, "lazuria.launch.Launch", "host", "--gameDir",
                    host.game.toString());
            p = padOf(world.await("LZFIX pad", 600));
            world.console("stop");
            world.waitFor(120);
            int x = p[0];
            int y = p[1];
            int z = p[2];
            String box = (x - 4) + "," + y + "," + (z - 4) + "," + (x + 4) + ",127," + (z + 4);
            // GuestA stands on the pad's middle: the Fabric block east of it, the box west, the charger south
            a.writeFile("script.txt", String.join("\n", "300 hold 200", use(302, x + 1, y, z), "310 hold 201",
                    use(312, x - 1, y, z), "320 hold 202", use(322, x, y, z + 1), "340 hold 4", use(342, x - 1, y + 1, z),
                    "360 clickitem 4 0 0 first", "370 click 0 0 0", "380 close", "400 hold 1256",
                    use(402, x, y + 1, z + 1), "430 dig " + (x + 1) + " " + (y + 1) + " " + z + " 1 60", "1100 trace final",
                    ""));
            // GuestB, south-east of it, empties the box into its last hotbar slot
            b.writeFile("script.txt", String.join("\n", use(200, x - 1, y + 1, z), "220 click 0 0 0",
                    "230 clickempty last", "240 close", "400 trace final", ""));
            host.start(in, in.java8(), List.of(), join(names, "-Dlazuria.host.trace="
                    + host.dir.resolve("trace.txt"), "-Dlazuria.host.trace-box=" + box,
                    "-Dlazuria.host.trace-every=10"),
                    "lazuria.launch.Launch", "host", "--gameDir", host.game.toString());
            host.await("[host] Done: hosting", 300);
            host.await("LZFIX pad " + x + " " + y + " " + z, 120);
            Path connect = run.resolve("guest-b/connect");
            guest(in, in.java8(), fixtures, a, port, box, (x + 0.5) + "," + (z + 0.5), 1200,
                    join(names, "-Daccept.collect=500"));
            guest(in, in.java8(), fixtures, b, port, box, (x + 3.5) + "," + (z - 2.5), 500,
                    join(names, "-Daccept.connect=" + connect));
            a.await("GUEST stands at", 300);
            for (String give : List.of("200 2", "201 1", "202 1", "4 8", "1256 1")) {
                host.console("give " + A + " " + give);
            }
            a.await("GUEST collected", 120);
            Files.writeString(connect, "");
            a.waitFor(300);
            b.waitFor(300);
            host.console("stop");
            host.waitFor(120);
        } finally {
            a.stop();
            b.stop();
            world.stop();
            host.stop();
        }
        MixedHost check = new MixedHost(in, host.game.resolve("saves/world"), p);
        check.logs(host, a, b);
        List<TraceRecord> hostTrace = TraceRecord.read(host.dir.resolve("trace.txt"));
        check.view(hostTrace, a);
        check.view(hostTrace, b);
        check.inventories(hostTrace, a, b);
        if (!check.failures.isEmpty()) {
            throw new AssertionError("mixed host acceptance, " + check.failures.size() + " failures (" + run + "):\n  "
                    + String.join("\n  ", check.failures));
        }
        System.out.println("mixed host acceptance: PASS (" + run + ")");
    }

    static int[] padOf(String line) {
        Matcher m = Pattern.compile("LZFIX pad (-?\\d+) (\\d+) (-?\\d+)").matcher(line);
        if (!m.matches()) {
            throw new IllegalStateException("not a pad line: " + line);
        }
        return new int[] {Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3))};
    }

    /** A script line: at {@code tick}, use the block at a place from above. */
    static String use(int tick, int x, int y, int z) {
        return tick + " use " + x + " " + y + " " + z + " 1";
    }

    static void guest(AcceptInputs in, Peer.Jvm jvm, FixtureBuild fixtures, Peer guest, int port, String box,
            String stand, int ticks, List<String> flags) throws IOException {
        List<String> properties = join(flags, "-Dlazuria.host.join=on", "-Daccept.server=127.0.0.1",
                "-Daccept.port=" + port, "-Daccept.player=" + guest.name, "-Daccept.stand=" + stand,
                "-Daccept.ticks=" + ticks, "-Daccept.blocks=" + guest.dir.resolve("blocks.txt"),
                "-Dlazuria.host.script=" + guest.game.resolve("script.txt"),
                "-Dlazuria.host.trace=" + guest.dir.resolve("trace.txt"), "-Dlazuria.host.trace-box=" + box,
                "-Dlazuria.host.trace-every=1000000", "-Daccept.driver.clientOfficial=" + fixtures.guestDriver,
                "-Daccept.driver.intermediary=" + fixtures.guestDriverIntermediary);
        guest.start(in, jvm, List.of(fixtures.guestBoot), properties, "lazuria.tests.accept.guest.GuestBoot",
                guest.game.toString());
    }

    /** What the host's and the guests' logs must show. */
    private void logs(Peer host, Peer a, Peer b) throws IOException {
        String log = host.logText();
        expect(log.contains("LZFIX fabric block 200"), "the host ran the Fabric mod's initializer");
        expect(log.contains("side split: mod_LzMl's tick hook runs once\n"),
                "the host runs the world-only tick hook once, not again for each guest");
        Matcher box = Pattern.compile("LZFIX box ticks 200 in (\\d+) world ticks").matcher(log);
        boolean boxFull = box.find();
        expect(boxFull && Integer.parseInt(box.group(1)) >= 200,
                "the host's tick hook advanced the box at most once a world tick: " + (boxFull ? box.group() : "no line"));
        long last = -1;
        Matcher tick = Pattern.compile("LZFIX tick (\\d+) time (\\d+)").matcher(log);
        while (tick.find()) {
            long time = Long.parseLong(tick.group(2));
            expect(last < 0 || time - last >= 200, "200 calls of the host's tick hook took " + (time - last)
                    + " world ticks (" + tick.group() + ")");
            last = time;
        }
        expect(last >= 0, "the host's tick hook ran");
        expect(count(log, "LZFIX wrench reset") == 1 && log.contains("LZFIX wrench reset " + pad[0] + " " + (pad[1] + 1)
                + " " + (pad[2] + 1) + " multiplayer false"),
                "the host ran Forge's use-first hook once, on GuestA's charger: " + count(log, "LZFIX wrench reset"));
        List<String> stored = new ArrayList<>();
        Matcher item = Pattern.compile("LZFIX box item (\\S+) multiplayer false").matcher(log);
        while (item.find()) {
            stored.add(item.group(1));
        }
        expect(stored.equals(List.of("4x8", "empty")),
                "the host's box took GuestA's 8 cobblestone and gave them to GuestB, through its screen: " + stored);
        expect(log.contains("conservation moves=") && log.contains("violations=0"),
                "the host's item conservation saw no violation");
        for (Peer guest : List.of(a, b)) {
            String text = guest.logText();
            expect(text.contains("GUEST done") && !text.contains("GUEST crashed") && !text.contains("GUEST uncaught"),
                    guest.name + " played to its end: " + guest.log);
        }
    }

    /** A guest's own final record against the host's first record after it that still shows the guest. */
    void view(List<TraceRecord> hostTrace, Peer guest) throws IOException {
        TraceRecord seen = TraceRecord.labelled(TraceRecord.read(guest.dir.resolve("trace.txt")), "final");
        if (seen == null) {
            failures.add(guest.name + " wrote no final trace record");
            return;
        }
        TraceRecord truth = TraceRecord.nearest(hostTrace, seen.time(), guest.name);
        if (truth == null) {
            failures.add("the host's trace never shows " + guest.name);
            return;
        }
        String at = " (" + guest.name + " at time " + seen.time() + ", host at " + truth.time() + ")";
        expect(seen.blocks().equals(truth.blocks()), guest.name + " sees the host's blocks on the pad: " + seen.blocks()
                + " vs " + truth.blocks() + at + "; cells unlike the host's save (x y z guest host): " + differences(guest));
        expect(seen.blockEntities().equals(truth.blockEntities()), guest.name + " sees the host's block entities: "
                + seen.blockEntities() + " vs " + truth.blockEntities() + at);
        expect(String.valueOf(seen.inventories().get(guest.name)).equals(truth.inventories().get(guest.name)),
                guest.name + " sees its inventory as the host keeps it: " + seen.inventories().get(guest.name) + " vs "
                        + truth.inventories().get(guest.name) + at);
        expect(truth.blockEntities().containsKey((pad[0] - 1) + " " + (pad[1] + 1) + " " + pad[2])
                && truth.blockEntities().containsKey(pad[0] + " " + (pad[1] + 1) + " " + (pad[2] + 1)),
                "the host keeps the box and the charger GuestA placed: " + truth.blockEntities().keySet() + at);
    }

    /**
     * The cells ({@code x y z guest-id:meta host-id:meta}, the first 12 and a count) where a guest's last view of the
     * trace box differs from the host's saved world, read through the world kit's region reader: what a failed
     * block comparison names.
     */
    private List<String> differences(Peer guest) {
        try (URLClassLoader kit = new URLClassLoader(new URL[] {in.loader.resolve("classes/worldkit").toUri().toURL()},
                ClassLoader.getPlatformClassLoader())) {
            Class<?> regionClass = kit.loadClass("lazuria.tools.worldkit.Region");
            Object region = regionClass.getConstructor(Path.class).newInstance(world);
            Method block = regionClass.getMethod("block", int.class, int.class, int.class);
            Method meta = regionClass.getMethod("meta", int.class, int.class, int.class);
            List<String> out = new ArrayList<>();
            int count = 0;
            for (String line : Files.readAllLines(guest.dir.resolve("blocks.txt"))) {
                int[] c = Stream.of(line.split(" ")).mapToInt(Integer::parseInt).toArray();
                String saved = block.invoke(region, c[0], c[1], c[2]) + ":" + meta.invoke(region, c[0], c[1], c[2]);
                if (!saved.equals(c[3] + ":" + c[4]) && count++ < 12) {
                    out.add(c[0] + " " + c[1] + " " + c[2] + " " + c[3] + ":" + c[4] + " " + saved);
                }
            }
            if (count > out.size()) {
                out.add((count - out.size()) + " more");
            }
            return out;
        } catch (IOException | ReflectiveOperationException error) {
            return List.of("unreadable: " + error);
        }
    }

    /**
     * The guests' inventories on the host: GuestA got its Fabric block back by pickup and keeps its wrench, its
     * other items went where it put them; GuestB holds the cobblestone it took out of the box.
     */
    private void inventories(List<TraceRecord> hostTrace, Peer a, Peer b) throws IOException {
        String ofA = finalInventory(hostTrace, a);
        List<String> stacks = List.of(ofA.split(" "));
        expect(stacks.stream().anyMatch(s -> s.endsWith("=200:0x2")), "GuestA picked its Fabric block up: " + ofA);
        expect(stacks.stream().anyMatch(s -> s.endsWith("=1256:0x1")), "GuestA keeps its wrench: " + ofA);
        expect(stacks.stream().noneMatch(s -> s.contains("=4:") || s.contains("=201:") || s.contains("=202:")),
                "GuestA placed the box and the charger and stored its cobblestone: " + ofA);
        String ofB = finalInventory(hostTrace, b);
        expect(ofB.equals("8=4:0x8"), "GuestB holds the 8 cobblestone it took from the box: " + ofB);
    }

    static String finalInventory(List<TraceRecord> hostTrace, Peer guest) throws IOException {
        TraceRecord seen = TraceRecord.labelled(TraceRecord.read(guest.dir.resolve("trace.txt")), "final");
        TraceRecord truth = seen == null ? null : TraceRecord.nearest(hostTrace, seen.time(), guest.name);
        return truth == null ? "" : truth.inventories().get(guest.name);
    }

    static List<String> join(List<String> first, String... rest) {
        List<String> all = new ArrayList<>(first);
        all.addAll(List.of(rest));
        return all;
    }

    void expect(boolean condition, String what) {
        if (!condition) {
            failures.add(what);
        }
    }

    static int count(String text, String marker) {
        int n = 0;
        for (int at = text.indexOf(marker); at >= 0; at = text.indexOf(marker, at + 1)) {
            n++;
        }
        return n;
    }

    /**
     * A free port below those the system hands to outgoing connections (32768 and up): a host binds it minutes later, and a
     * port asked of the system had gone to some other game's connection by then.
     */
    static int freePort() throws IOException {
        for (int tries = 0; tries < 100; tries++) {
            int port = java.util.concurrent.ThreadLocalRandom.current().nextInt(20000, 32000);
            try (ServerSocket socket = new ServerSocket(port, 1, InetAddress.getLoopbackAddress())) {
                return socket.getLocalPort();
            } catch (java.net.BindException taken) {
                // the next one
            }
        }
        throw new IOException("no free port between 20000 and 32000");
    }

    static void delete(Path dir) throws IOException {
        if (Files.exists(dir)) {
            try (Stream<Path> walk = Files.walk(dir)) {
                for (Path p : walk.sorted(Comparator.reverseOrder()).toList()) {
                    Files.delete(p);
                }
            }
        }
    }
}
