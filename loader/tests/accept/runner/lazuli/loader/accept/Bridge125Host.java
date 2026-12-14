package lazuli.loader.accept;

import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

/**
 * The 1.2.5 bridge on a Lazuli host: a dedicated host and one headless guest with the same 1.2.5 mods
 * ({@code args[0]}, Iron Chests and EnderStorage with CodeChickenCore), checked on what the guest sees.
 *
 * <ol>
 *   <li>The host makes its world and the guest joins once, so the host's save shows where the guest stands and
 *       the ground around it.
 *   <li>Both start again. The guest walks to a flat spot, places an iron chest east of it and opens it from the
 *       host's container, puts 8 cobblestone in, places an ender chest west of it, clicks the ender chest's middle
 *       dye button with an ink sac (the host changes its frequency) and opens it.
 *   <li>Checked: the guest opened both menus with the host's window ids, custom payloads crossed the side
 *       channel on the mods' channels, the guest's blocks and block entities are the host's, and the host keeps
 *       the cobblestone in the iron chest and a frequency other than 0 on the ender chest.
 * </ol>
 *
 * <p>Options: {@code iron=<block id>} (181), {@code ender=<block id>} (241). The player's 1.2.5 JAR is
 * {@code $LAZULI_CLIENT125}; the run's folder {@code $LAZULI_ACCEPT_RUN}, else
 * {@code target/loader/accept/bridge125-host}. Run through {@code MixedHostAcceptance.java bridge125-host}.
 */
public final class Bridge125Host {
    static final String GUEST = "GuestA";
    private final List<String> failures = new ArrayList<>();

    private Bridge125Host() {
    }

    public static void main(Path root, String[] args) throws Exception {
        AcceptInputs in = new AcceptInputs(root);
        Path mods = Path.of(args[0]);
        int iron = option(args, "iron", 181);
        int ender = option(args, "ender", 241);
        String own = System.getenv("LAZULI_ACCEPT_RUN");
        Path run = own == null || own.isEmpty() ? root.resolve("target/loader/accept/bridge125-host") : Path.of(own);
        MixedHost.delete(run);
        FixtureBuild fixtures = new FixtureBuild(in, run.resolve("fixtures"));
        Peer host = new Peer("host", run.resolve("host"));
        Peer guest = new Peer(GUEST, run.resolve("guest"));
        int port = MixedHost.freePort();
        install(in, host, mods);
        install(in, guest, mods);
        host.writeFile("server.properties", "server-ip=127.0.0.1\nserver-port=" + port + "\nlevel-name=world\n"
                + "level-seed=125\nonline-mode=false\nspawn-monsters=false\nspawn-animals=false\nview-distance=5\n");
        host.writeFile("ops.txt", GUEST + "\n");
        double[] at;
        Spot spot;
        try {
            at = survey(in, fixtures, host, guest, port);
            spot = Spot.find(in, host.game.resolve("saves/world"), at);
            System.out.println("bridge125 host: the guest stood at " + at[0] + " " + at[1] + " " + at[2] + "; " + spot);
            scene(in, fixtures, host, guest, port, spot, iron, ender);
        } finally {
            guest.stop();
            host.stop();
        }
        Bridge125Host check = new Bridge125Host();
        check.check(in, host, guest, spot);
        if (!check.failures.isEmpty()) {
            throw new AssertionError("bridge125 host, " + check.failures.size() + " failures (" + run + "):\n  "
                    + String.join("\n  ", check.failures));
        }
        System.out.println("bridge125 host: PASS (" + run + ")");
    }

    /** The loader and the 1.2.5 mods in {@code mods/}, quiet sound. */
    private static void install(AcceptInputs in, Peer peer, Path mods) throws Exception {
        Files.createDirectories(peer.game.resolve("mods"));
        Files.copy(in.loader.resolve("dist/lazuli-loader-b1.7.3-client-0.1.0.jar"),
                peer.game.resolve("mods/lazuli-loader-b1.7.3-client-0.1.0.jar"));
        try (Stream<Path> files = Files.list(mods)) {
            for (Path mod : files.sorted().toList()) {
                Files.copy(mod, peer.game.resolve("mods/" + mod.getFileName()));
            }
        }
        peer.writeFile("options.txt", "music:0.0\nsound:0.0\n");
    }

    /** The first start: the world is made, the guest joins and stands; its place, from the host's trace. */
    private static double[] survey(AcceptInputs in, FixtureBuild fixtures, Peer host, Peer guest, int port)
            throws Exception {
        Path trace = host.dir.resolve("survey.txt");
        startHost(in, host, List.of("-Dlazuli.loader.host.trace=" + trace, "-Dlazuli.loader.host.trace-every=20"));
        startGuest(in, fixtures, guest, port, "0,0,0,0,0,0", null, 200, null);
        guest.waitFor(300);
        host.console("stop");
        host.waitFor(120);
        double[] at = null;
        for (String line : Files.readAllLines(trace, StandardCharsets.UTF_8)) {
            String[] w = line.split(" ");
            if (w[0].equals("P") && w[1].equals(GUEST)) {
                at = new double[] {Double.parseDouble(w[2]), Double.parseDouble(w[3]), Double.parseDouble(w[4])};
            }
        }
        if (at == null) {
            throw new IllegalStateException("the host never traced " + GUEST + ": " + host.log + ", " + guest.log);
        }
        return at;
    }

    /** The second start: the guest's script around the spot. */
    private static void scene(AcceptInputs in, FixtureBuild fixtures, Peer host, Peer guest, int port, Spot s,
            int iron, int ender) throws Exception {
        int g = s.ground;
        String look = String.format(Locale.ROOT, "%.2f %.2f", 90.0, Math.toDegrees(Math.asin(0.6825
                / Math.sqrt(4 + 0.6825 * 0.6825))));
        guest.writeFile("script.txt", String.join("\n",
                "200 hold " + iron, use(202, s.x + 2, g, s.z),
                "230 hold 4", use(232, s.x + 2, g + 1, s.z), "250 clickitem 4 0 0 first", "260 click 0 0 0", "270 close",
                "300 hold " + ender, use(302, s.x - 2, g, s.z),
                "330 hold 351", "332 look " + look, use(340, s.x - 2, g + 1, s.z),
                "360 select 8", use(362, s.x - 2, g + 1, s.z), "390 close",
                "430 trace final", ""));
        String box = (s.x - 4) + "," + g + "," + (s.z - 4) + "," + (s.x + 4) + "," + (g + 3) + "," + (s.z + 4);
        startHost(in, host, List.of("-Dlazuli.loader.host.trace=" + host.dir.resolve("trace.txt"),
                "-Dlazuli.loader.host.trace-box=" + box, "-Dlazuli.loader.host.trace-every=10"));
        startGuest(in, fixtures, guest, port, box, (s.x + 0.5) + "," + (s.z + 0.5), 600,
                guest.game.resolve("script.txt"));
        guest.await("GUEST stands at", 300);
        // the host learns that the guest looks down a few ticks later; given before that, items fly off its feet
        Thread.sleep(3000);
        for (String give : List.of(iron + " 1", "4 8", ender + " 1", "351 1")) {
            host.console("give " + GUEST + " " + give);
        }
        guest.waitFor(300);
        host.console("stop");
        host.waitFor(120);
    }

    static String use(int tick, int x, int y, int z) {
        return tick + " use " + x + " " + y + " " + z + " 1";
    }

    private static void startHost(AcceptInputs in, Peer host, List<String> flags) throws Exception {
        List<String> properties = new ArrayList<>(flags);
        jar125(properties);
        host.start(in, in.java8(), List.of(), properties, "lazuli.loader.launch.Launch", "host", "--gameDir",
                host.game.toString());
        host.await("[host] Done: hosting", 600);
    }

    private static void startGuest(AcceptInputs in, FixtureBuild fixtures, Peer guest, int port, String box,
            String stand, int ticks, Path script) throws Exception {
        List<String> properties = new ArrayList<>(List.of("-Dlazuli.loader.host.join=on", "-Daccept.server=127.0.0.1",
                "-Daccept.port=" + port, "-Daccept.player=" + guest.name, "-Daccept.ticks=" + ticks,
                "-Daccept.blocks=" + guest.dir.resolve("blocks.txt"), "-Dlazuli.loader.host.trace-box=" + box,
                "-Dlazuli.loader.host.trace=" + guest.dir.resolve("trace.txt"),
                "-Dlazuli.loader.host.trace-every=1000000", "-Daccept.driver.clientOfficial=" + fixtures.guestDriver,
                "-Daccept.driver.intermediary=" + fixtures.guestDriverIntermediary));
        if (stand != null) {
            properties.add("-Daccept.stand=" + stand);
        }
        if (script != null) {
            properties.add("-Dlazuli.loader.host.script=" + script);
        }
        jar125(properties);
        guest.start(in, in.java8(), List.of(fixtures.guestBoot), properties, "lazuli.loader.accept.guest.GuestBoot",
                guest.game.toString());
    }

    private static void jar125(List<String> properties) {
        String jar = System.getenv("LAZULI_CLIENT125");
        if (jar != null && !jar.isEmpty()) {
            properties.add("-Dlazuli.loader.bridge125.client-jar=" + jar);
        }
    }

    private void check(AcceptInputs in, Peer host, Peer guest, Spot s) throws Exception {
        String hostLog = host.logText();
        String guestLog = guest.logText();
        Path loaderLog = guest.game.resolve("lazuli-loader.log");
        String guestLoader = Files.exists(loaderLog) ? Files.readString(loaderLog) : "";
        expect(guestLog.contains("GUEST done") && !guestLog.contains("GUEST crashed")
                && !guestLog.contains("GUEST uncaught"), "the guest played to its end: " + guest.log);
        expect(guestLoader.contains("joined a host with the same id tables"), "the guest joined with the host's plan");
        for (String line : (hostLog + guestLoader).split("\n")) {
            if (line.contains("custom payloads ") || line.contains("host menu ")) {
                System.out.println("bridge125 host: " + line.trim());
            }
        }
        expect(guestLoader.contains("custom payloads from the host on channel IronChest"),
                "Iron Chests' description payload reached the guest");
        expect(guestLoader.contains("custom payloads from the host on channel EnderStorage"),
                "EnderStorage's description payload reached the guest");
        expect(count(guestLoader, "host menu ") >= 2, "the guest opened two menus from the host's containers");
        List<TraceRecord> hostTrace = TraceRecord.read(host.dir.resolve("trace.txt"));
        TraceRecord seen = TraceRecord.labelled(TraceRecord.read(guest.dir.resolve("trace.txt")), "final");
        TraceRecord truth = seen == null ? null : TraceRecord.nearest(hostTrace, seen.time(), GUEST);
        if (seen == null || truth == null) {
            failures.add("no final trace of the guest, or no host record after it");
        } else {
            expect(seen.blocks().equals(truth.blocks()), "the guest sees the host's blocks");
            expect(seen.blockEntities().equals(truth.blockEntities()), "the guest sees the host's block entities: "
                    + seen.blockEntities() + " vs " + truth.blockEntities());
        }
        Object chest = Spot.tile(in, host.game.resolve("saves/world"), s.x + 2, s.ground + 1, s.z);
        Object enderChest = Spot.tile(in, host.game.resolve("saves/world"), s.x - 2, s.ground + 1, s.z);
        System.out.println("bridge125 host: the host saved the iron chest " + chest);
        System.out.println("bridge125 host: the host saved the ender chest " + enderChest);
        expect(String.valueOf(chest).contains("Count=8") && String.valueOf(chest).contains("id=4"),
                "the host's iron chest holds the guest's 8 cobblestone");
        Object freq = enderChest instanceof Map ? ((Map<?, ?>) enderChest).get("freq") : null;
        expect(freq instanceof Number && ((Number) freq).intValue() != 0,
                "the guest's dye click gave the host's ender chest a frequency: " + freq);
    }

    private void expect(boolean condition, String what) {
        if (!condition) {
            failures.add(what);
        }
    }

    private static int count(String text, String marker) {
        return MixedHost.count(text, marker);
    }

    private static int option(String[] args, String name, int fallback) {
        for (String arg : args) {
            if (arg.startsWith(name + "=")) {
                return Integer.parseInt(arg.substring(name.length() + 1));
            }
        }
        return fallback;
    }

    /**
     * Where the scene plays, read from the host's save: a block {@code x z} near the guest whose ground
     * ({@code ground}) is flat with the blocks two east and two west, with room above each.
     */
    record Spot(int x, int ground, int z) {
        static Spot find(AcceptInputs in, Path world, double[] at) throws Exception {
            try (URLClassLoader kit = kit(in)) {
                Class<?> type = kit.loadClass("lazuli.loader.tool.worldkit.Region");
                Object region = type.getConstructor(Path.class).newInstance(world);
                Method block = type.getMethod("block", int.class, int.class, int.class);
                int cx = (int) Math.floor(at[0]);
                int cz = (int) Math.floor(at[2]);
                for (int r = 0; r <= 8; r++) {
                    for (int dx = -r; dx <= r; dx++) {
                        for (int dz = -r; dz <= r; dz++) {
                            if (Math.max(Math.abs(dx), Math.abs(dz)) != r) {
                                continue;
                            }
                            int x = cx + dx;
                            int z = cz + dz;
                            int ground = ground(block, region, x, z);
                            boolean flat = ground > 0;
                            for (int ox = -2; ox <= 2 && flat; ox++) {
                                flat = ground(block, region, x + ox, z) == ground;
                            }
                            if (flat) {
                                return new Spot(x, ground, z);
                            }
                        }
                    }
                }
            }
            throw new IllegalStateException("no flat ground near " + at[0] + " " + at[2]);
        }

        /** The top block of a column when it is solid ground with two air blocks above it, else -1. */
        private static int ground(Method block, Object region, int x, int z) throws Exception {
            for (int y = 126; y > 1; y--) {
                int id = (Integer) block.invoke(region, x, y, z);
                if (id != 0) {
                    boolean solid = id == 1 || id == 2 || id == 3 || id == 12 || id == 13 || id == 24;
                    return solid ? y : -1;
                }
            }
            return -1;
        }

        static Object tile(AcceptInputs in, Path world, int x, int y, int z) throws Exception {
            try (URLClassLoader kit = kit(in)) {
                Class<?> type = kit.loadClass("lazuli.loader.tool.worldkit.Region");
                Object region = type.getConstructor(Path.class).newInstance(world);
                return type.getMethod("tile", int.class, int.class, int.class).invoke(region, x, y, z);
            }
        }

        private static URLClassLoader kit(AcceptInputs in) throws Exception {
            return new URLClassLoader(new URL[] {in.loader.resolve("classes/worldkit").toUri().toURL()},
                    ClassLoader.getPlatformClassLoader());
        }
    }
}
