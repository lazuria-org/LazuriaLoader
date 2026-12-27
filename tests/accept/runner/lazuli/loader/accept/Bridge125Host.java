package lazuli.loader.accept;

import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;

/**
 * The 1.2.5 bridge on a Lazuli host: a dedicated host and one headless guest with the same 1.2.5 mods
 * ({@code args[0]}), checked on what the guest sees.
 *
 * <ol>
 *   <li>The host makes its world and the guest joins once, so the host's save shows where the guest stands and
 *       the ground around it.
 *   <li>Both start again. The guest walks to a flat spot and plays the scene ({@link Bridge125Scenes}): Iron
 *       Chests and EnderStorage with CodeChickenCore ({@code scene=chests}, the default), BuildCraft and
 *       RedPower ({@code scene=machines}), IndustrialCraft 2 ({@code scene=power}), Equivalent Exchange 2
 *       ({@code scene=exchange}), Railcraft ({@code scene=rails}), or one mod machine ({@link Bridge125Machine}:
 *       {@code scene=forestry}, {@code deployer}, {@code condenser} or {@code buffer}), or an oracle case played
 *       by the guest ({@link Bridge125Case}: {@code scene=case case=<file>}, its own mods, any folder argument).
 *   <li>Checked: the guest played to its end with the host's plan, the guest's blocks and block entities are the
 *       host's (its last views from 170 ticks before the scene's end on, against the host's record once the host
 *       held still around one: {@link TraceRecord#settled}), and the scene's own checks.
 * </ol>
 *
 * <p>Options: {@code scene=chests|machines|power|exchange|rails|forestry|deployer|condenser|buffer|chain|case};
 * {@code track=<block id>} (205),
 * {@code loader=<block id>} (204); {@code iron=<block id>} (181), {@code ender=<block id>}
 * (241), {@code machine=<block id>} (152), {@code lamp=<block id>} (147), {@code generator=<block id>} (246),
 * {@code store=<block id>} (227), {@code collector=<block id>} (175), {@code tablet=<block id>} (179),
 * {@code put=<item id>} (the machine scenes' item). The player's
 * 1.2.5 JAR is {@code $LAZULI_CLIENT125}; the run's folder {@code $LAZULI_ACCEPT_RUN}, else
 * {@code target/loader/accept/bridge125-host}; a pack beside the 1.2.5 mods as {@link OracleBase} reads it. Run
 * through {@code MixedHostAcceptance.java bridge125-host}.
 */
public final class Bridge125Host {
    static final String GUEST = "GuestA";
    /** Ticks a host change may take to reach the guest's view: the host must hold still that long before it. */
    static final long SETTLE = 10;
    /**
     * Ticks the scene's script starts later than its own ticks say: the guest stands at its spot after a walk of
     * up to {@link #REACH} blocks, and the host's gives follow 3 seconds after that, given again while missing.
     */
    static final int LATER = 300;
    private final List<String> failures = new ArrayList<>();
    /** The Java both peers run: Java 8, or the pack's ({@link OracleBase#jvm}). */
    private static Peer.Jvm jvm;
    /**
     * Wide block ids on both peers ({@code ids.extend}): an oracle case's original configuration numbers blocks as
     * Forge 1.2.5 does, up to 4095 (Railcraft's).
     */
    private static boolean wide;

    private Bridge125Host() {
    }

    public static void main(Path root, String[] args) throws Exception {
        AcceptInputs in = new AcceptInputs(root);
        Bridge125Scenes play = Bridge125Scenes.of(args);
        wide = play instanceof Bridge125Case;
        List<Path> mods = play.mods(Path.of(args[0]));
        OracleBase pack = OracleBase.fromEnvironment();
        jvm = pack.jvm(in);
        String own = System.getenv("LAZULI_ACCEPT_RUN");
        Path run = own == null || own.isEmpty() ? root.resolve("target/loader/accept/bridge125-host") : Path.of(own);
        MixedHost.delete(run);
        FixtureBuild fixtures = new FixtureBuild(in, run.resolve("fixtures"));
        Peer host = new Peer("host", run.resolve("host"));
        Peer guest = new Peer(GUEST, run.resolve("guest"));
        int port = MixedHost.freePort();
        install(in, host, mods, play, pack);
        install(in, guest, mods, play, pack);
        host.writeFile("server.properties", "server-ip=127.0.0.1\nserver-port=" + port + "\nlevel-name=world\n"
                + "level-seed=125\nonline-mode=false\nspawn-monsters=false\nspawn-animals=false\nview-distance=5\n");
        host.writeFile("ops.txt", GUEST + "\n");
        double[] at;
        Spot spot;
        try {
            at = survey(in, fixtures, host, guest, port);
            spot = null;
            for (int join = 1; spot == null; join++) {
                try {
                    spot = Spot.find(in, host.game.resolve("saves/world"), at, play.footprint());
                } catch (IllegalStateException none) {
                    if (join == 3) { // no flat ground within its reach thrice (dunes): the guest is moved to some
                        spot = Spot.anywhere(in, host.game.resolve("saves/world"), at, play.footprint());
                        at = new double[] {spot.x() + 0.5, spot.ground() + 1.0, spot.z() + 0.5};
                        PlayerFile.place(host.game.resolve("saves/world/players/" + GUEST + ".dat"), at[0], at[1],
                                at[2]);
                        break;
                    }
                    // a new player lands at a random place near the spawn: the guest joins anew elsewhere
                    System.out.println("bridge125 host: " + none.getMessage() + "; the guest joins anew");
                    Files.deleteIfExists(host.game.resolve("saves/world/players/" + GUEST + ".dat"));
                    at = survey(in, fixtures, host, guest, port);
                }
            }
            System.out.println("bridge125 host: the guest stood at " + at[0] + " " + at[1] + " " + at[2] + "; " + spot);
            play.prepare(host.game.resolve("saves/world"));
            scene(in, fixtures, host, guest, port, spot, play);
        } finally {
            guest.stop();
            host.stop();
        }
        Bridge125Host check = new Bridge125Host();
        check.check(in, host, guest, spot, play);
        if (!check.failures.isEmpty()) {
            throw new AssertionError("bridge125 host, " + check.failures.size() + " failures (" + run + "):\n  "
                    + String.join("\n  ", check.failures));
        }
        System.out.println("bridge125 host: PASS (" + run + ")");
    }

    /**
     * The pack ({@link OracleBase}: the 1.2.5 mods alone, or beside another pack), the loader and the 1.2.5 mods in
     * {@code mods/}, the original's configuration for a case, quiet sound.
     */
    private static void install(AcceptInputs in, Peer peer, List<Path> mods, Bridge125Scenes play, OracleBase pack)
            throws Exception {
        pack.lay(peer);
        Files.copy(in.loader.resolve("dist/lazuli-loader-b1.7.3-client-0.1.0.jar"),
                peer.game.resolve("mods/lazuli-loader-b1.7.3-client-0.1.0.jar"), StandardCopyOption.REPLACE_EXISTING);
        for (Path mod : mods) {
            Files.copy(mod, peer.game.resolve("mods/" + mod.getFileName()), StandardCopyOption.REPLACE_EXISTING);
        }
        if (play instanceof Bridge125Case kase) {
            pack.layConfig(Bridge125CaseCheck.originalRun(kase).resolve("config"), peer.game);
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
            Bridge125Scenes play) throws Exception {
        int g = s.ground;
        List<String> script = new ArrayList<>();
        for (String line : play.script(s)) { // later than the scene's ticks: the host's gives arrive first
            int space = line.indexOf(' ');
            script.add((Integer.parseInt(line.substring(0, space)) + LATER) + line.substring(space));
        }
        for (int tick = play.length() - 170 + LATER; tick <= play.length() - 70 + LATER; tick += 20) {
            script.add(tick + " trace final"); // compared with the first host record settled around one of them
        }
        script.add("");
        guest.writeFile("script.txt", String.join("\n", script));
        String box = (s.x - 4) + "," + g + "," + (s.z - 4) + "," + (s.x + 4) + "," + (g + 3) + "," + (s.z + 4);
        startHost(in, host, List.of("-Dlazuli.loader.host.trace=" + host.dir.resolve("trace.txt"),
                "-Dlazuli.loader.host.trace-box=" + box, "-Dlazuli.loader.host.trace-every=10"));
        startGuest(in, fixtures, guest, port, box, (s.x + 0.5) + "," + (s.z + 0.5), play.length() + LATER,
                guest.game.resolve("script.txt"));
        guest.await("GUEST stands at", 300);
        // the host learns that the guest looks down a few ticks later; given before that, items fly off its feet
        Thread.sleep(3000);
        List<String> missing = play.gives();
        for (int round = 0; round < 4 && !missing.isEmpty(); round++) {
            if (round > 0) {
                System.out.println("bridge125 host: the guest holds none of " + missing + " yet; given again");
            }
            for (String give : missing) {
                host.console("give " + GUEST + " " + give);
            }
            Thread.sleep(5000);
            missing = missing(host.dir.resolve("trace.txt"), missing);
        }
        guest.waitFor(Math.max(300, (play.length() + LATER) / 20 + 120)); // a long case's ticks, 20 a second
        host.console("stop");
        host.waitFor(120);
    }

    /**
     * The gives ({@code <id> <count>}) whose item the guest does not hold in the host's last trace record: a give
     * drops the stack at the guest's feet, and one dropped before the host placed the guest firmly is lost.
     */
    private static List<String> missing(Path trace, List<String> gives) throws Exception {
        String held = "";
        for (String line : Files.readAllLines(trace, StandardCharsets.UTF_8)) {
            if (line.startsWith("P " + GUEST + " ")) {
                held = " " + line;
            }
        }
        List<String> out = new ArrayList<>();
        for (String give : gives) {
            if (!held.contains("=" + give.substring(0, give.indexOf(' ')) + ":")) {
                out.add(give);
            }
        }
        return out;
    }

    static String use(int tick, int x, int y, int z) {
        return tick + " use " + x + " " + y + " " + z + " 1";
    }

    private static void startHost(AcceptInputs in, Peer host, List<String> flags) throws Exception {
        List<String> properties = new ArrayList<>(flags);
        jar125(properties);
        host.start(in, jvm, List.of(), properties, "lazuli.loader.launch.Launch", "host", "--gameDir",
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
        guest.start(in, jvm, List.of(fixtures.guestBoot), properties, "lazuli.loader.accept.guest.GuestBoot",
                guest.game.toString());
    }

    private static void jar125(List<String> properties) {
        String jar = System.getenv("LAZULI_CLIENT125");
        if (jar != null && !jar.isEmpty()) {
            properties.add("-Dlazuli.loader.bridge125.client-jar=" + jar);
        }
        if (wide) {
            properties.add("-Dlazuli.loader.ids.extend=on");
        }
    }

    private void check(AcceptInputs in, Peer host, Peer guest, Spot s, Bridge125Scenes play) throws Exception {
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
        List<TraceRecord> hostTrace = TraceRecord.read(host.dir.resolve("trace.txt"));
        java.util.function.BiPredicate<TraceRecord, TraceRecord> same = (a, b) -> a.blocks().equals(b.blocks())
                && (play.clientCopies() ? a.blockEntities().equals(b.blockEntities())
                        : a.blockEntities().keySet().equals(b.blockEntities().keySet()));
        TraceRecord seen = null;
        TraceRecord truth = null;
        for (TraceRecord record : TraceRecord.read(guest.dir.resolve("trace.txt"))) {
            if (record.label().equals("final") && truth == null) {
                seen = record;
                truth = TraceRecord.settled(hostTrace, record, GUEST, SETTLE, same);
            }
        }
        if (seen == null || truth == null) {
            failures.add("no final trace of the guest with host records settled around it (" + SETTLE + " ticks)");
        } else {
            System.out.println("bridge125 host: the guest's view at " + seen.time() + " against the host's at "
                    + truth.time());
            expect(seen.blocks().equals(truth.blocks()), "the guest sees the host's blocks");
            expect(same.test(seen, truth), "the guest sees the host's block entities: " + seen.blockEntities()
                    + " vs " + truth.blockEntities());
        }
        play.check(in, host.game.resolve("saves/world"), guestLoader, s, this::expect);
    }

    private void expect(boolean condition, String what) {
        if (!condition) {
            failures.add(what);
        }
    }

    static String text(String[] args, String name, String fallback) {
        for (String arg : args) {
            if (arg.startsWith(name + "=")) {
                return arg.substring(name.length() + 1);
            }
        }
        return fallback;
    }

    static int option(String[] args, String name, int fallback) {
        for (String arg : args) {
            if (arg.startsWith(name + "=")) {
                return Integer.parseInt(arg.substring(name.length() + 1));
            }
        }
        return fallback;
    }

    /** How far from where the guest stood a spot may be: the guest finds its way within 16 blocks. */
    static final int REACH = 16;

    /**
     * Where the scene plays, read from the host's save: the block {@code x z} nearest the guest along ground
     * level with the ground it stood on (so it walks there: {@link #REACH}), whose ground ({@code ground}) is
     * flat with the scene's room ({@link Bridge125Scenes#footprint}), with room above each.
     */
    record Spot(int x, int ground, int z) {
        static Spot find(AcceptInputs in, Path world, double[] at, int[] room) throws Exception {
            try (URLClassLoader kit = kit(in)) {
                Class<?> type = kit.loadClass("lazuli.loader.tool.worldkit.Region");
                Object region = type.getConstructor(Path.class).newInstance(world);
                Method block = type.getMethod("block", int.class, int.class, int.class);
                int cx = (int) Math.floor(at[0]);
                int cz = (int) Math.floor(at[2]);
                int level = (int) Math.floor(at[1]) - 1;
                // nearest first along level ground from where the guest stood: the guest walks there without a climb
                java.util.ArrayDeque<int[]> queue = new java.util.ArrayDeque<>();
                java.util.Set<Long> seen = new java.util.HashSet<>();
                queue.add(new int[] {cx, cz});
                seen.add(((long) cx << 32) ^ (cz & 0xFFFFFFFFL));
                while (!queue.isEmpty()) {
                    int[] cell = queue.poll();
                    int x = cell[0];
                    int z = cell[1];
                    if (flat(block, region, x, z, level, room)) {
                        return new Spot(x, level, z);
                    }
                    for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                        int nx = x + d[0];
                        int nz = z + d[1];
                        boolean near = Math.abs(nx - cx) <= REACH && Math.abs(nz - cz) <= REACH;
                        if (near && seen.add(((long) nx << 32) ^ (nz & 0xFFFFFFFFL))
                                && ground(block, region, nx, nz, true) == level) {
                            queue.add(new int[] {nx, nz});
                        }
                    }
                }
            }
            throw new IllegalStateException("no flat ground near " + at[0] + " " + at[2]);
        }

        /** Whether the column and the room around it ({@link Bridge125Scenes#footprint}) are ground at that level. */
        private static boolean flat(Method block, Object region, int x, int z, int level, int[] room) throws Exception {
            boolean flat = ground(block, region, x, z, false) == level;
            int north = room.length > 3 ? room[2] : 0; // {west, east, south} or {west, east, north, south}
            int depth = room[room.length - 1] - north + 1;
            for (int o = 0; o < (room[1] - room[0] + 1) * depth && flat; o++) {
                flat = ground(block, region, x + room[0] + o % (room[1] - room[0] + 1),
                        z + north + o / (room[1] - room[0] + 1), false) == level;
            }
            return flat;
        }

        /**
         * The flat spot nearest where the guest stood at any level, within the chunks the host saved around it
         * ({@link #WIDE} blocks), when none is within its walk: the guest is then placed on it before it joins.
         */
        static Spot anywhere(AcceptInputs in, Path world, double[] at, int[] room) throws Exception {
            try (URLClassLoader kit = kit(in)) {
                Class<?> type = kit.loadClass("lazuli.loader.tool.worldkit.Region");
                Object region = type.getConstructor(Path.class).newInstance(world);
                Method block = type.getMethod("block", int.class, int.class, int.class);
                int cx = (int) Math.floor(at[0]);
                int cz = (int) Math.floor(at[2]);
                for (int r = 0; r <= WIDE; r++) { // the square ring r
                    for (int i = 0; i < Math.max(1, 8 * r); i++) {
                        int side = r == 0 ? 0 : i / (2 * r);
                        int step = r == 0 ? 0 : i % (2 * r) - r;
                        int x = cx + (side == 0 ? step : side == 1 ? r : side == 2 ? -step : -r);
                        int z = cz + (side == 0 ? -r : side == 1 ? step : side == 2 ? r : -step);
                        int level = ground(block, region, x, z, false);
                        if (level >= 0 && flat(block, region, x, z, level, room)) {
                            return new Spot(x, level, z);
                        }
                    }
                }
            }
            throw new IllegalStateException("no flat ground within " + WIDE + " blocks of " + at[0] + " " + at[2]);
        }

        /** How far from where the guest stood {@link #anywhere} looks: the chunks a host keeps around a player. */
        static final int WIDE = 64;

        /**
         * The top block of a column when it is solid ground with two air blocks above it, else -1; with
         * {@code covered}, also under tall grass, flowers, mushrooms or a snow layer, which the guest walks through.
         */
        private static int ground(Method block, Object region, int x, int z, boolean covered) throws Exception {
            for (int y = 126; y > 1; y--) {
                int id = (Integer) block.invoke(region, x, y, z);
                boolean cover = covered && (id == 31 || id == 32 || (id >= 37 && id <= 40) || id == 78);
                if (id != 0 && !cover) {
                    boolean solid = id == 1 || id == 2 || id == 3 || id == 12 || id == 13 || id == 24 || id == 82;
                    return solid ? y : -1;
                }
            }
            return -1;
        }

        static int block(AcceptInputs in, Path world, int x, int y, int z) throws Exception {
            try (URLClassLoader kit = kit(in)) {
                Class<?> type = kit.loadClass("lazuli.loader.tool.worldkit.Region");
                Object region = type.getConstructor(Path.class).newInstance(world);
                return (Integer) type.getMethod("block", int.class, int.class, int.class).invoke(region, x, y, z);
            }
        }

        static Object tile(AcceptInputs in, Path world, int x, int y, int z) throws Exception {
            try (URLClassLoader kit = kit(in)) {
                Class<?> type = kit.loadClass("lazuli.loader.tool.worldkit.Region");
                Object region = type.getConstructor(Path.class).newInstance(world);
                return type.getMethod("tile", int.class, int.class, int.class).invoke(region, x, y, z);
            }
        }

        @SuppressWarnings("unchecked")
        static java.util.List<Object> entities(AcceptInputs in, Path world, int x, int z) throws Exception {
            try (URLClassLoader kit = kit(in)) {
                Class<?> type = kit.loadClass("lazuli.loader.tool.worldkit.Region");
                Object region = type.getConstructor(Path.class).newInstance(world);
                return (java.util.List<Object>) type.getMethod("entities", int.class, int.class).invoke(region, x, z);
            }
        }

        static URLClassLoader kit(AcceptInputs in) throws Exception {
            return new URLClassLoader(new URL[] {in.loader.resolve("classes/worldkit").toUri().toURL()},
                    ClassLoader.getPlatformClassLoader());
        }
    }
}
