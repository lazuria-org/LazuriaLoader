package lazuria.tests.accept;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;

/**
 * The oracle's cases ({@code src/playtest/resources/oracle125/*.case}) played by a guest on a dedicated host, against
 * the original 1.2.5's own traces of them, the ones single player is compared with.
 *
 * <pre>
 * java src/playtest/probes/accept/MixedHostAcceptance.java guests125 [--again] [--hand] [--view=CHUNKS] CASE...
 * java src/playtest/probes/accept/MixedHostAcceptance.java guests125 --play=machines|death|far|keys|trade|stuck|steer CASE...
 * java src/playtest/probes/accept/MixedHostAcceptance.java guests125 --play=machines|screens --all CASE
 * java src/playtest/probes/accept/MixedHostAcceptance.java guests125 --play=gifts --lan CASE
 * java src/playtest/probes/accept/MixedHostAcceptance.java guests125 --play=free STOCK [ticks] [seed] [guests]
 * </pre>
 *
 * <p>Host and guest are two processes that run in step ({@code guest/together/HostSide}): the case's world side acts in
 * the host's world, and each act of its player (a use, a click, a button, a closed screen) is the guest's own client's,
 * by the packets it sends. What is compared, for each case:
 *
 * <ol>
 *   <li>{@code host}: the host's world, the guest's inventory, cursor and open menu as the host holds them, and the
 *       screen the guest's client shows, against the original at each of its samples, by the oracle's own comparison
 *       ({@link TraceCompare});
 *   <li>{@code guest}: what the guest's client shows (blocks, block entities, entities, inventory, cursor, menu, screen)
 *       against the host at the same tick ({@link GuestViews} names what a client is not told);
 *   <li>{@code back}: the same once the guest left and joined again, and once it went out of sight and returned; its
 *       inventory is the one it left with;
 *   <li>the host ticks its entities before its world, as the original's single player does ({@code host.tick-order}),
 *       and every fact is compared at the very tick; with {@code --official-order} it ticks as it does for players,
 *       the world first, and a fact may be one tick early. Machines then drift from the original where two of their
 *       clocks meet (forestry.fabricator.glass and bc.pump-tank matched at every tick in single player's order,
 *       forestry.arboretum.saplings but for the age of one sapling), so that play shows crashes and views, not the original's
 *       numbers;
 *   <li>with {@code --hand}, the guest puts each stack into its block through the block's own screen
 *       ({@code guest/together/HandGame}), with the same comparison;
 *   <li>with {@code --again}, {@code again}: the same once the host stopped and was started on the saved world.
 * </ol>
 *
 * {@code --play} plays two guests at once ({@link GuestPlays}). The mods, packs ({@code $ORACLE125_PACK}) and inputs are {@link Oracle125}'s; the runs stay in
 * {@code $LAZURIA_ACCEPT_RUN}, else {@code target/loader/accept/guests125}.
 */
public final class Guests125 {
    static final String GUEST = "GuestA";
    private final AcceptInputs in;
    private final OracleInputs oracle;
    private final FixtureBuild fixtures;
    private final Path run;
    private int sessions;
    private boolean hand;
    private boolean official;
    /** Whether the host lets a guest hang in the air (its {@code allow-flight}). */
    private boolean flight = true;
    /** Whether a play goes through each block the pack has, not the cases' alone. */
    boolean all;
    /** Whether the host of a play has monsters: without, one a play makes is gone at its first tick. */
    private boolean monsters;
    /** Whether the host is a player's own game, open to the guests, and not a dedicated one. */
    boolean lan;
    /** The host's view distance in chunks. */
    private int view = 5;
    private int failed;

    private Guests125(AcceptInputs in, Path run) throws Exception {
        this.in = in;
        this.run = run;
        oracle = new OracleInputs(in);
        fixtures = new FixtureBuild(in, run.resolve("fixtures"));
    }

    public static void main(Path root, String[] args) throws Exception {
        String own = System.getenv("LAZURIA_ACCEPT_RUN");
        Guests125 play = new Guests125(new AcceptInputs(root), own == null || own.isEmpty()
                ? root.resolve("target/loader/accept/guests125") : Path.of(own));
        boolean again = List.of(args).contains("--again");
        play.hand = List.of(args).contains("--hand");
        play.all = List.of(args).contains("--all");
        play.lan = List.of(args).contains("--lan");
        play.official = List.of(args).contains("--official-order");
        List<Path> cases = new ArrayList<>();
        String kind = null;
        for (String arg : args) {
            if (!arg.startsWith("--")) {
                cases.add(Path.of(arg).toAbsolutePath());
            } else if (arg.startsWith("--view=")) {
                play.view = Integer.parseInt(arg.substring(7));
            } else if (arg.startsWith("--play=")) {
                kind = arg.substring(7);
            }
        }
        if (kind != null && kind.equals("free")) {
            GuestPlays.free(play, List.of(args).stream().filter(arg -> !arg.startsWith("--")).toList(), play.run);
            return;
        } else if (kind != null) {
            // on a deck a guest stands, under a bunny it glides: a host must not take it for flying
            play.flight = !List.of("steer", "bunny").contains(kind);
            play.monsters = kind.equals("reached");
            GuestPlays.play(play, kind, cases, play.run.resolve(kind));
            return;
        }
        while (!cases.isEmpty()) { // a case that ends the session leaves the others to the next
            int played = play.session(again ? cases.subList(0, 1) : cases, again);
            cases = new ArrayList<>(cases.subList(played, cases.size()));
        }
        if (play.failed > 0) {
            throw new IllegalStateException(play.failed + " cases do not hold for a guest");
        }
    }

    private void verdict(Path caseFile, List<String> differences) {
        failed += differences.isEmpty() ? 0 : 1;
        System.out.println("guests125: " + caseFile.getFileName() + (differences.isEmpty() ? " MATCH" : " DIVERGED"));
        differences.forEach(d -> System.out.println("  " + d));
    }

    /** One host and guest play the cases one after another in one world; answers how many have their verdict. */
    private int session(List<Path> cases, boolean again) throws Exception {
        OracleBase pack = OracleBase.fromEnvironment();
        List<Path> mods = Oracle125.mods(cases.get(0));
        List<Path> originals = new ArrayList<>();
        List<String> traces = new ArrayList<>();
        String origin = "";
        boolean monsters = false;
        boolean betaOnly = Oracle125.betaOnly(cases.get(0));
        Path dir = run.resolve("session" + ++sessions);
        MixedHost.delete(dir);
        for (Path caseFile : cases) {
            Path original;
            try {
                original = Oracle125.originals(in, oracle, caseFile, Oracle125.mods(caseFile), List.of("a", "b"));
            } catch (IllegalStateException error) {
                if (originals.isEmpty()) {
                    verdict(caseFile, List.of("no original to compare with: " + error.getMessage()));
                    return 1;
                }
                break; // the next session's, which names it
            }
            String place = Files.exists(original.resolve("origin")) ? Files.readString(original.resolve("origin")) : "";
            boolean mobs = Files.readAllLines(caseFile, StandardCharsets.UTF_8).stream()
                    .anyMatch(line -> line.startsWith("@") && line.contains(" difficulty "));
            if (!originals.isEmpty() && (!Oracle125.mods(caseFile).equals(mods) || !place.equals(origin)
                    || mobs != monsters || Oracle125.betaOnly(caseFile) != betaOnly)) {
                break; // other mods, another place, a host with monsters or other content: the next session's
            }
            origin = place;
            monsters = mobs;
            originals.add(original);
            Path trace = dir.resolve(caseFile.getFileName().toString().replace(".case", "") + "/trace.txt");
            Files.createDirectories(trace.getParent());
            traces.add(trace.toString());
        }
        List<Path> playing = cases.subList(0, originals.size());
        Peer guest = new Peer(GUEST, dir.resolve("guest"));
        int port = MixedHost.freePort();
        Peer host = install(dir, List.of(guest), port, mods, originals.get(0).resolve("config"), pack, monsters);
        List<String> properties = new ArrayList<>(List.of("-Daccept.scenario=" + String.join(":", playing.stream().map(Path::toString)
                .toList()), "-Daccept.trace=" + String.join(":", traces), "-Dscenario.origin=" + origin));
        if (betaOnly) {
            properties.add("-Dlazuria.bridge125.beta-only=on");
        }
        if (!pack.tag.isEmpty()) { // beside a pack some mods number their own (OwnNumbers)
            properties.add("-Daccept.original=" + originals.get(0).resolve("config"));
        }
        int[] over = {0};
        TickLines faults = new TickLines();
        try {
            together(host, List.of(guest), port, pack, properties, () -> {
                Path trace = Path.of(traces.get(over[0]));
                Path caseFile = playing.get(over[0]);
                List<String> out = compared(new GuestViews(caseFile, originals.get(over[0]), !pack.tag.isEmpty(),
                        official ? 1 : 0), trace);
                over[0]++;
                out.addAll(faults.next(host, guest));
                if (again) {
                    try {
                        out.addAll(again(caseFile, host, guest, port, pack, properties, trace, originals.get(0)));
                    } catch (IllegalStateException error) { // the case has its number already: said here, or never
                        out.add("again: could not play: " + error.getMessage());
                    }
                }
                verdict(caseFile, out);
            }, playing.size());
        } catch (IllegalStateException error) {
            if (over[0] < playing.size()) {
                verdict(playing.get(over[0]++), List.of("could not play: " + error.getMessage()));
            }
        }
        return over[0];
    }

    private static List<String> compared(GuestViews views, Path trace) throws IOException {
        List<String> out = new ArrayList<>(views.host(trace));
        out.addAll(views.guest("guest", trace, beside(trace, ".guest")));
        out.addAll(views.tags("guest", beside(trace, ".tags")));
        out.addAll(views.gauges(beside(trace, ".gauges")));
        out.addAll(views.looks(beside(trace, ".looks")));
        out.addAll(views.guest("back", beside(trace, ".back"), beside(trace, ".back.guest")));
        out.addAll(views.kept("back", trace, beside(trace, ".back")));
        out.addAll(views.tags("back", beside(trace, ".back.tags")));
        return out;
    }

    /** The host stops, saved, and is started again on its world, where the guest comes back. */
    private List<String> again(Path caseFile, Peer host, Peer guest, int port, OracleBase pack, List<String> properties,
            Path trace, Path original) throws Exception {
        host.waitFor(120);
        List<String> second = new ArrayList<>(properties);
        second.add("-Daccept.again=true");
        for (Peer peer : List.of(host, guest)) {
            peer.stop();
            Files.move(peer.log, peer.log.resolveSibling(peer.name + "-first.log"), StandardCopyOption.REPLACE_EXISTING);
        }
        Files.move(beside(trace, ".back"), beside(trace, ".back.first"));
        List<String> out = new ArrayList<>();
        together(host, List.of(guest), port, pack, second, () -> {
            GuestViews views = new GuestViews(caseFile, original, !pack.tag.isEmpty(), official ? 1 : 0);
            out.addAll(views.guest("again", beside(trace, ".back"), beside(trace, ".back.guest")));
            out.addAll(views.kept("again", beside(trace, ".back.first"), beside(trace, ".back")));
        }, 1);
        return out;
    }

    private static Path beside(Path trace, String suffix) {
        return trace.resolveSibling(trace.getFileName() + suffix);
    }

    /** The folder of the original's traces and configuration of the case. */
    Path original(Path caseFile) throws Exception {
        return Oracle125.originals(in, oracle, caseFile, Oracle125.mods(caseFile), List.of("a", "b"));
    }

    /** One play of several guests from start to end; answers its host. */
    Peer play(Path dir, List<String> names, List<Path> mods, Path config, List<String> properties) throws Exception {
        return play(dir, names, mods, config, properties, null);
    }

    /** How often a play that starts its host again does so ({@code ACCEPT_RESTARTS}): once, unless a fault comes seldom. */
    static final int RESTARTS = Integer.parseInt(System.getenv().getOrDefault("ACCEPT_RESTARTS", "1"));

    /** One play, and with {@code again} a second one on the same world, the host stopped and started, with those properties. */
    Peer play(Path dir, List<String> names, List<Path> mods, Path config, List<String> properties, List<String> again)
            throws Exception {
        MixedHost.delete(dir);
        OracleBase pack = OracleBase.fromEnvironment();
        List<Peer> guests = new ArrayList<>();
        for (String name : names) {
            guests.add(new Peer(name, dir.resolve(name)));
        }
        int port = MixedHost.freePort();
        Peer host = install(dir, guests, port, mods, config, pack, monsters);
        together(host, guests, port, pack, properties, () -> { }, 1);
        for (int time = 0; again != null && time < RESTARTS; time++) {
            for (Peer peer : java.util.stream.Stream.concat(java.util.stream.Stream.of(host), guests.stream()).toList()) {
                Files.move(peer.log, peer.log.resolveSibling(peer.name + (time == 0 ? "-first.log" : "-again" + time
                        + ".log")), StandardCopyOption.REPLACE_EXISTING);
            }
            List<String> second = new ArrayList<>(properties);
            second.addAll(again);
            together(host, guests, port, pack, second, () -> { }, 1);
        }
        return host;
    }

    /** The host's and its guests' folders; answers the host. */
    private Peer install(Path dir, List<Peer> guests, int port, List<Path> mods, Path config, OracleBase pack,
            boolean monsters) throws IOException {
        Peer host = new Peer("host", dir.resolve("host"));
        install(host, mods, config, pack);
        for (Peer guest : guests) {
            install(guest, mods, config, pack);
        }
        host.writeFile("server.properties", "server-ip=127.0.0.1\nserver-port=" + port + "\nlevel-name=world\n"
                + "level-seed=125\nonline-mode=false\nspawn-monsters=" + monsters + "\nspawn-animals=true\n"
                + "allow-flight=" + flight + "\nview-distance=" + view + "\n");
        host.writeFile("ops.txt", String.join("\n", guests.stream().map(guest -> guest.name).toList()) + "\n");
        return host;
    }

    private void install(Peer peer, List<Path> mods, Path config, OracleBase pack) throws IOException {
        pack.lay(peer);
        Files.copy(in.loader.resolve("dist/lazuria-loader-b1.7.3-client-0.1.0.jar"),
                peer.game.resolve("mods/lazuria-loader-b1.7.3-client-0.1.0.jar"), StandardCopyOption.REPLACE_EXISTING);
        for (Path mod : mods) {
            Files.copy(mod, peer.game.resolve("mods").resolve(mod.getFileName()), StandardCopyOption.REPLACE_EXISTING);
        }
        pack.layConfig(config, peer.game);
        if (lan || !peer.name.equals("host")) { // a dedicated host needs no word to be silent (rule dedicated.no-sound)
            peer.writeFile("options.txt", pack.options("music:0.0\nsound:0.0\n"));
        }
    }

    /** What follows each play as it ends. */
    private interface Over {
        void compare() throws Exception;
    }

    /** Starts the host and its guest, compares each play as it ends, and waits until the host saved and stopped. */
    private void together(Peer host, List<Peer> guests, int port, OracleBase pack, List<String> play, Over over, int plays)
            throws Exception {
        List<String> properties = new ArrayList<>(List.of("-Dlazuria.bridge125.beta-only=off")); // as the mods were made
        properties.addAll(play); // free play turns it on
        properties.addAll(List.of("-Daccept.together=" + MixedHost.freePort(), "-Dscenario.speed=20", "-Daccept.hand=" + hand,
                "-Daccept.driver.clientOfficial=" + fixtures.guestDriver,
                "-Daccept.driver.intermediary=" + fixtures.guestDriverIntermediary,
                "-Dlazuria.bridge125.client-jar=" + oracle.home.resolve(oracle.pins.getProperty("minecraft.file")),
                "-Dlazuria.ids.extend=on"));
        List<String> hosting = new ArrayList<>(properties);
        hosting.add("-Dlazuria.host.driver=lazuria.tests.accept.guest.together.HostSide");
        hosting.add("-Dlazuria.host.tick-order=" + (official ? "official" : "single"));
        Oracle125.awaitMemory();
        try {
            if (lan) { // its player stands in its world; the guests' join is the only thing that differs
                hosting.addAll(List.of("-Dlazuria.host.mode=lan", "-Dlazuria.host.port=" + port, "-Dlazuria.host.allow-flight=true",
                        "-Dlazuria.host.spawn-monsters=false", "-Daccept.world=world", "-Daccept.seed=125",
                        "-Daccept.ticks=1000000", "-Daccept.lan=true"));
            }
            host.start(in, pack.jvm(in), List.of(fixtures.guestBoot), hosting, lan
                    ? "lazuria.tests.accept.guest.GuestBoot" : "lazuria.tests.accept.guest.HostBoot",
                    host.game.toString());
            for (Peer guest : guests) {
                List<String> joining = new ArrayList<>(properties);
                joining.addAll(List.of("-Dlazuria.host.join=on", "-Daccept.port=" + port, "-Daccept.player="
                        + guest.name));
                guest.start(in, pack.jvm(in), List.of(fixtures.guestBoot), joining,
                        "lazuria.tests.accept.guest.GuestBoot", guest.game.toString());
            }
            for (int i = 1; i <= plays; i++) {
                host.await("TOGETHER over " + i + "\n", seconds(properties));
                over.compare();
            }
            host.waitFor(120);
        } finally {
            for (Peer guest : guests) {
                guest.stop();
            }
            host.stop();
        }
    }

    /** How long a play may take: an evening its hours, a free play a fifth of a second for each tick of six guests. */
    private static int seconds(List<String> properties) {
        int ticks = properties.stream().filter(each -> each.startsWith("-Daccept.ticks=")).mapToInt(each -> Integer.parseInt(
                each.substring(each.indexOf('=') + 1))).max().orElse(0);
        return properties.contains("-Daccept.play=evening") ? 9000 : Math.max(3000, ticks / 5);
    }
}
