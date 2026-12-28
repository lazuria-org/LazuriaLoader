package lazuria.tests.accept.guest.together;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import lazuria.multiplayer.game.server.Host;
import lazuria.tests.accept.guest.OwnNumbers;
import lazuria.tests.accept.guest.PackPlay;
import lazuria.tests.accept.guest.scenario.Scenario;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.Entity;
import net.minecraft.inventory.Inventory;

/**
 * An oracle case ({@code accept.scenario}) played by a guest on this host, tick by tick as the original played it: the
 * host's world and the guest's belongings are traced at every tick ({@code accept.trace}), and what the guest's client
 * shows at each of the case's samples ({@code <trace>.guest}). Then the guest leaves and joins again beside what it
 * built ({@code <trace>.back} and {@code .back.guest}, from tick 0), and goes out of sight of it and returns (from
 * tick {@link #FAR}). With {@code accept.again} the host was started again on the saved world: only the return is
 * traced.
 */
final class CasePlay implements HostSide.Play {
    /** The return from afar's first tick in the trace of the returns. */
    static final int FAR = 1000;
    /** Ticks each return is traced, a guest's view every {@link #VIEW}. */
    private static final int RETURN = 60;
    private static final int VIEW = 20;
    /** Ticks a guest just in the world waits before the case, as single player's driver does. */
    private static final int SETTLE = 40;
    private final Host host;
    private final Mate mate;
    private final HostedGame game;
    private final String trace;
    private final int[] box = {-3, -1, -3, 3, 3, 3};
    private final boolean again = Boolean.getBoolean("accept.again");
    private int sample = 20;
    private int pad = 6;
    private int level = 100;
    private boolean traced;
    private final String played;
    private Scenario scenario;
    private int[] origin;
    private Views here;
    private Stage stage;
    private LooksCheck looks;
    private int ticks;
    private int caseTick = -40;

    /** What the play does each tick for now. */
    private interface Stage {
        boolean tick() throws IOException;
    }

    /** The case {@code caseFile}, traced to {@code trace}; the guest joins first, or stays from the case before. */
    CasePlay(Host host, Mate mate, String caseFile, String trace) throws IOException {
        this.host = host;
        this.mate = mate;
        this.trace = trace;
        game = Boolean.getBoolean("accept.hand") ? new HandGame(host, mate) : new HostedGame(host, mate);
        OwnNumbers.tell(System.getProperty("accept.original"), host.settings.gameDir);
        String file = PackPlay.translate(caseFile, trace, host.settings.gameDir);
        List<String> lines = new ArrayList<>();
        for (String line : Files.readAllLines(Paths.get(file), StandardCharsets.UTF_8)) {
            String[] f = line.trim().split("\\s+");
            if (f[0].equals("sample")) {
                sample = Integer.parseInt(f[1]);
            } else {
                lines.add(line);
            }
            traced |= f[0].equals("player");
            if (f[0].equals("level")) {
                level = Integer.parseInt(f[1]);
            } else if (f[0].equals("pad")) {
                pad = Integer.parseInt(f[1]);
            } else if (f[0].equals("box")) {
                for (int i = 0; i < 6; i++) {
                    box[i] = Integer.parseInt(f[i + 1]);
                }
            }
        }
        lines.add(0, "sample 1"); // each tick of the host's, so a tick's shift against the original can be told
        Path every = Paths.get(trace + ".every.case");
        Files.write(every, lines, StandardCharsets.UTF_8);
        played = every.toString();
        game.speed(Float.parseFloat(System.getProperty("scenario.speed", "1")));
        if (mate.gone()) {
            mate.ask("join");
            stage = this::joining;
        } else {
            stage = this::settling;
        }
    }

    @Override
    public boolean tick() throws IOException {
        mate.tick();
        if (mate.gone() && ticks > 6000) {
            throw new IllegalStateException(mate.name + " did not come into the world");
        }
        ticks++;
        return stage.tick();
    }

    private void next(Stage then) {
        stage = then;
        ticks = 0;
    }

    private boolean joining() {
        if (mate.arrived()) {
            next(this::settling);
        }
        return false;
    }

    /** How far from the case's origin the case before may have built or dropped. */
    private static final int WIPE = 24;

    /**
     * What the case before built goes: contents first, then the blocks from the top down, as a chest the next floor
     * falls on would drop them there, and a torch or a sapling whose ground goes first. What still falls is taken
     * away before the case starts.
     */
    private void wipe() {
        int[] at = {(int) Math.floor(mate.player().x), (int) Math.floor(mate.player().z)};
        for (Object o : host.world.blockEntities.toArray()) {
            BlockEntity e = (BlockEntity) o;
            for (int i = 0; e instanceof Inventory && i < ((Inventory) e).getSize(); i++) {
                ((Inventory) e).setItem(i, null);
            }
        }
        for (int y = 126; y >= Math.min(level, 100) - 1 && mate.player().y > 90.0; y--) {
            for (int x = at[0] - WIPE; x <= at[0] + WIPE; x++) {
                for (int z = at[1] - WIPE; z <= at[1] + WIPE; z++) {
                    if (host.world.getBlock(x, y, z) != 0 && (y != 99 || Math.abs(x - at[0]) > 1
                            || Math.abs(z - at[1]) > 1)) { // the ground under the guest's feet stays
                        host.world.setBlock(x, y, z, 0);
                    }
                }
            }
        }
    }

    private boolean settling() throws IOException {
        if (ticks == 1 && !again) {
            wipe();
        }
        if (ticks < SETTLE) {
            return false;
        }
        mate.act("close"); // a pack's notice over the world
        if (again) {
            String[] at = new String(Files.readAllBytes(Paths.get(trace + ".origin")), StandardCharsets.UTF_8).split(" ");
            origin = new int[] {Integer.parseInt(at[0]), Integer.parseInt(at[1]), Integer.parseInt(at[2])};
            next(() -> loading(() -> returned(0)));
            return false;
        }
        java.util.Arrays.fill(mate.player().inventory.items, null);
        java.util.Arrays.fill(mate.player().inventory.armor, null);
        mate.player().health = 20; // the case before may have hurt it or left it burning
        mate.player().onFireTimer = 0;
        for (Object e : host.world.entities.toArray()) {
            if (e != mate.player()) {
                ((Entity) e).remove();
            }
        }
        scenario = new Scenario(game, played, trace);
        scenario.tick(); // the case finds its place and stands the player there
        origin = new int[] {(int) Math.floor(mate.player().x), level, (int) Math.floor(mate.player().z + 1.5)};
        Files.write(Paths.get(trace + ".origin"), (origin[0] + " " + origin[1] + " " + origin[2]).getBytes(
                StandardCharsets.UTF_8));
        next(() -> loading(this::started));
        return false;
    }

    /** The guest stands in the air until its client has the chunks the case plays in, and a floor is under it. */
    private boolean loading(Stage then) throws IOException {
        if (ticks > 1200) {
            throw new IllegalStateException(mate.name + "'s client never got the case's chunks");
        }
        int reach = pad + 1;
        boolean loaded = true;
        for (int[] c : new int[][] {{0, -2}, {-reach, -reach}, {-reach, reach}, {reach, -reach}, {reach, reach}}) {
            int x = origin[0] + c[0];
            int z = origin[2] + c[1];
            if (!again && scenario != null && caseTick == -40) {
                game.setBlock(x, level - 1, z, 1, 0);
            }
            loaded &= mate.act("loaded " + x + " 0 " + z).equals("true"); // bedrock: the chunk is there
        }
        if (caseTick == -40 && !again) {
            game.stand(origin[0] + 0.5, level, origin[2] - 1.5, 0.0F, 30.0F);
        }
        return loaded && then.tick();
    }

    private boolean started() {
        mate.act("trace " + trace + ".guest " + text(origin) + " " + text(box) + " " + traced);
        scenario.beforeTick();
        looks = new LooksCheck(host, mate, game, origin, box);
        next(this::playing);
        return false;
    }

    /** The guest's view at the tick, and what its stacks hold beyond their numbers beside what the host's hold. */
    private void sampled(int tick) throws IOException {
        mate.act("sample " + tick);
        String shown = mate.act("tags");
        String held = Tags.of(mate.player());
        Files.write(Paths.get(trace + (here == null ? "" : ".back") + ".tags"), (tick + "|" + held + "|" + shown + "\n")
                .getBytes(StandardCharsets.UTF_8), java.nio.file.StandardOpenOption.CREATE,
                java.nio.file.StandardOpenOption.APPEND);
    }

    private boolean playing() throws IOException {
        boolean done = scenario.tick();
        caseTick++;
        looks.tick(caseTick);
        if (caseTick >= 0 && caseTick % sample == 0 || done) {
            sampled(caseTick);
        }
        if (!done) {
            scenario.beforeTick();
            return false;
        }
        looks.write(trace + ".looks");
        mate.act("close-trace");
        PackPlay.traced(trace, game::itemName);
        PackPlay.traced(trace + ".guest", game::itemName);
        game.print("TOGETHER played " + caseTick + " ticks; the guest leaves, its chat:" + mate.act("chat"));
        GaugeCheck gauges = new GaugeCheck(host, mate, game, trace + ".gauges", origin, box);
        next(() -> {
            if (gauges.tick()) {
                mate.leave();
                next(this::leaving);
            }
            return false;
        });
        return false;
    }

    /** The guest is away a while, then joins again where it left. */
    private boolean leaving() {
        if (!mate.gone() || ticks < 60) {
            return false;
        }
        mate.ask("join");
        next(() -> {
            if (mate.arrived()) {
                next(() -> loading(() -> returned(0)));
            }
            return false;
        });
        return false;
    }

    private boolean returned(int from) throws IOException {
        if (here == null) {
            here = new Views(game, trace + ".back", origin, box, traced);
            mate.act("trace " + trace + ".back.guest " + text(origin) + " " + text(box) + " " + traced);
        }
        next(() -> {
            here.sample(from + ticks);
            if (ticks % VIEW == 0) {
                sampled(from + ticks);
            }
            if (ticks < RETURN) {
                return false;
            }
            if (from == 0) {
                away();
                return false;
            }
            here.close();
            mate.act("close-trace");
            PackPlay.traced(trace + ".back", game::itemName);
            PackPlay.traced(trace + ".back.guest", game::itemName);
            return true;
        });
        return false;
    }

    /** Out of sight of what it built, long enough for the host to let its chunks go, and back. */
    private void away() {
        double[] at = {mate.player().x, mate.player().y, mate.player().z};
        float yaw = mate.player().yaw;
        float pitch = mate.player().pitch;
        next(() -> {
            game.stand(at[0] + 600.0, 110.0, at[2] + 600.0, yaw, pitch);
            if (ticks < 80) {
                return false;
            }
            game.stand(at[0], at[1], at[2], yaw, pitch);
            next(() -> loading(() -> returned(FAR)));
            return false;
        });
    }

    private static String text(int[] numbers) {
        StringBuilder out = new StringBuilder();
        for (int n : numbers) {
            out.append(out.length() == 0 ? "" : " ").append(n);
        }
        return out.toString();
    }
}
