package lazuria.tests.accept.guest.scenario;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

/**
 * One oracle case played in a game ({@link Game}): the same text runs on the original 1.2.5 client and on Beta with
 * the bridge, tick by tick, and each writes the same trace ({@link Recorder}). A case is lines of
 *
 * <pre>
 * ticks 400                 how long the case plays, in game ticks from its start
 * sample 20                 a trace every 20 ticks (and at the end)
 * pad 6                     a stone floor of radius 6 at y 99 under the origin, air up to y 115
 * level 60                  the origin's height instead of 100, for what depends on it (IC2's jetpacks lose their
 *                           lift near the top of the world, which is 128 blocks high in Beta and 256 in 1.2.5)
 * box -3 -1 -3 3 3 3        the traced box, from the origin
 * seed 125                  the world's random, reseeded at the start and from it at each tick's start and end
 *                           and before its block entities tick
 * biome Forest              the origin stands in that biome, the nearest such column on a 16-block grid
 * player                    the player's health, place and item tags (a tool's charge) are traced too
 * rain                      it rains all along (no thunder), else the sky stays clear: a farmland under rain
 *                           never dries, so a random block tick, which the games do not share, cannot turn it to dirt
 * mods ARCHIVE...           the 1.2.5 archives it needs, by file name (read by the runner only)
 * beta-only                 Beta plays it with 1.2.5's own content kept out, as people play (read by the runner only)
 * tolerate REGEX # why      (read by the comparator only)
 * &#64;0 set 0 0 0 205 1        a step at a tick: set, tp, aim, hold, use, sneakuse, useitem, interact, attack, mine, letgo,
 *                           put, give, enchant (slot, number, level), cursor, click, close, button, mouse, key, type, drop, spawn, push, seed, time,
 *                           difficulty, heal, select (a hotbar slot), press and release (a key by its LWJGL number, held
 *                           in between, as the player's own keyboard; -99 the mouse button that uses what is held)
 * &#64;3 aim 1.5 0.1 0.5        turns the player's eyes to a place: a mod that traces the look again (RedPower's
 *                           covers, wires and gates) finds what a player points at there
 * &#64;9 letgo                 lets go of the mining button, so a block of several parts loses one
 * &#64;9 mouse -80 12 0        a click on the open screen, from its middle; key 28 13: a key by number and
 *                           character; type dir%20a: the characters, %0D for the return key
 * &#64;4 spawn Brainy%20Zombie 0.5 0 3.5   an entity by its registered name, %20 for a space
 * </pre>
 *
 * The origin is the player's column at the start, at y 100 or its level; each place is counted from it. An item is
 * {@code id[:damage][*count]}, {@code -} for none.
 */
public final class Scenario {
    private final Game game;
    private final List<String[]> steps = new ArrayList<>();
    private final Recorder recorder;
    private int ticks = 200;
    private int sample = 20;
    private int pad = 6;
    private int level = 100;
    private long seed = 125L;
    private String biome;
    private boolean rain;
    private boolean player;
    private int[] box;
    /** The case's tick: from -40, while the player goes to the origin and its chunks load, to {@link #ticks}. */
    private int tick = -41;
    private int[] origin;
    private int[] mining;

    public Scenario(Game game, String caseFile, String traceFile) throws IOException {
        this.game = game;
        box = new int[] {-3, -1, -3, 3, 3, 3};
        for (String raw : Files.readAllLines(Paths.get(caseFile), StandardCharsets.UTF_8)) {
            String line = raw.contains("#") && !raw.startsWith("tolerate") ? raw.substring(0, raw.indexOf('#')) : raw;
            String[] f = line.trim().split("\\s+");
            if (f[0].isEmpty() || f[0].equals("tolerate") || f[0].equals("mods") || f[0].equals("about")
                    || f[0].equals("beta-only")) {
                continue;
            }
            switch (f[0]) {
                case "ticks": ticks = Integer.parseInt(f[1]); break;
                case "sample": sample = Integer.parseInt(f[1]); break;
                case "pad": pad = Integer.parseInt(f[1]); break;
                case "level": level = Integer.parseInt(f[1]); break;
                case "seed": seed = Long.parseLong(f[1]); break;
                case "biome": biome = f[1]; break;
                case "rain": rain = true; break;
                case "player": player = true; break;
                case "box":
                    for (int i = 0; i < 6; i++) {
                        box[i] = Integer.parseInt(f[i + 1]);
                    }
                    break;
                default:
                    if (!f[0].startsWith("@")) {
                        throw new IllegalArgumentException("case line: " + raw);
                    }
                    steps.add(f);
            }
        }
        recorder = new Recorder(game, box, player, traceFile);
    }

    /**
     * Before the game's own tick: the world's random as the last tick of the case left it. Between ticks the client
     * draws frames, as many as the machine is fast, and a frame may draw from it.
     */
    public void beforeTick() {
        if (tick >= 0) {
            game.seed(seed ^ (tick + 1) * 0x9E3779B97F4A7C15L);
        }
    }

    /** One game tick of the case, after the game's own; true once it is done. */
    public boolean tick() {
        if (++tick == -40) {
            locate();
            game.speed(Float.parseFloat(System.getProperty("scenario.speed", "1")));
        }
        if (tick < 0) {
            game.teleport(origin[0] + 0.5, level, origin[2] - 1.5, 0.0F, 30.0F);
            return false;
        }
        if (tick == 0) {
            start();
        }
        if (rain) {
            game.rain();
        } else {
            game.calm();
        }
        for (String[] step : steps) {
            if (Integer.parseInt(step[0].substring(1)) == tick) {
                try {
                    run(step);
                } catch (RuntimeException | LinkageError error) { // the trace records what the step threw, the game goes on
                    game.print("SCENARIO @" + tick + " " + step[1] + " threw " + error);
                    recorder.thrown(tick, String.join(" ", step), error);
                }
            }
        }
        if (mining != null && game.mining(mining[0], mining[1], mining[2], mining[3])) {
            mining = null;
        }
        if (tick % sample == 0 || tick == ticks) {
            recorder.sample(tick);
        }
        if (tick == ticks) {
            recorder.close();
            return true;
        }
        // the world's random starts each tick alike in both games: each draws from it its own way in between (the
        // ground around differs, so its random block ticks do), and a mod's chance (a squeezer's mulch) would else
        // be the games' difference, not the mod's
        game.seed(seed ^ (tick + 1) * 0x9E3779B97F4A7C15L);
        return false;
    }

    /**
     * The origin: the column nearest the world's centre, on a 16-block grid, whose traced box stands wholly in the
     * case's biome (any biome when it names none); the player waits above it while its chunks load. Not the player's
     * own column: Beta places a new player at random. With {@code scenario.origin} ({@code x,y,z}, where the original
     * played the case) that column when it fits, else the nearest whose box keeps each block's side of the axes:
     * a mod that truncates a negative place toward zero (BuildCraft's quarry centre) acts there as in the original.
     */
    private void locate() {
        String wanted = System.getProperty("scenario.origin", "");
        int[] like = null;
        if (!wanted.isEmpty()) {
            String[] at = wanted.split(",");
            like = new int[] {Integer.parseInt(at[0]), level, Integer.parseInt(at[2])};
            origin = like.clone();
            if (fits()) {
                return;
            }
        }
        for (int[] sides : like == null ? new int[][] {null} : new int[][] {like, null}) {
            origin = new int[] {0, level, 0};
            for (int r = 0; r < 160 && !fitsLike(sides); r++) {
                for (int i = 0; i < 8 * r && !fitsLike(sides); i++) { // the square ring r
                    int side = i / (2 * r);
                    int step = i % (2 * r) - r;
                    int[] d = side == 0 ? new int[] {step, -r} : side == 1 ? new int[] {r, step} : side == 2
                            ? new int[] {-step, r} : new int[] {-r, -step};
                    origin[0] = 16 * d[0];
                    origin[2] = 16 * d[1];
                }
            }
            if (fitsLike(sides)) {
                return;
            }
        }
        throw new IllegalStateException("no " + biome + " within 2560 blocks of the world's centre");
    }

    /** The box fits here, and each of its blocks stands on the same side of the x and z axes as from {@code like}. */
    private boolean fitsLike(int[] like) {
        if (like != null) {
            for (int a = 0; a <= 2; a += 2) {
                if ((origin[a] + box[a] < 0) != (like[a] + box[a] < 0)
                        || (origin[a] + box[a + 3] < 0) != (like[a] + box[a + 3] < 0)
                        || (origin[a] + box[a] < 0) != (origin[a] + box[a + 3] < 0) && origin[a] != like[a]) {
                    return false;
                }
            }
        }
        return fits();
    }

    private boolean fits() {
        if (biome == null) {
            return true;
        }
        for (int dx = box[0]; dx <= box[3]; dx++) {
            for (int dz = box[2]; dz <= box[5]; dz++) {
                if (!biome.equals(game.biome(origin[0] + dx, origin[2] + dz))) {
                    return false;
                }
            }
        }
        return true;
    }

    /** The pad under the origin, the player on it, the time of day and the world's random. */
    private void start() {
        recorder.origin(origin);
        for (int dx = -pad; dx <= pad; dx++) {
            for (int dz = -pad; dz <= pad; dz++) {
                for (int y = level - 1; y <= level + 15; y++) {
                    game.setBlock(origin[0] + dx, y, origin[2] + dz, y == level - 1 ? 1 : 0, 0);
                }
            }
        }
        game.teleport(origin[0] + 0.5, level, origin[2] - 1.5, 0.0F, 30.0F);
        game.setTime(1000L);
        game.seed(seed);
        // and again before the block entities tick: what the game draws first in its tick (its entities, its
        // client's effects drawn at frame rate) differs between the games and from run to run, and a machine's
        // chance (a bee's comb, a research theory) would else be that difference, not the mod's
        long[] tileTicks = {0L};
        game.seedBlockEntities(origin[0], origin[1], origin[2],
                () -> (seed + ++tileTicks[0]) * 0xC2B2AE3D27D4EB4FL);
        game.print("SCENARIO origin " + origin[0] + " " + origin[1] + " " + origin[2] + " in "
                + game.biome(origin[0], origin[2]));
    }

    private void run(String[] f) {
        String op = f[1];
        StringBuilder said = new StringBuilder("SCENARIO @" + tick + " " + op);
        switch (op) {
            case "set": game.setBlock(x(f, 2), y(f, 3), z(f, 4), Integer.parseInt(f[5]), Integer.parseInt(f[6])); break;
            case "tp":
                game.teleport(origin[0] + Double.parseDouble(f[2]), origin[1] + Double.parseDouble(f[3]),
                        origin[2] + Double.parseDouble(f[4]), Float.parseFloat(f[5]), Float.parseFloat(f[6]));
                break;
            case "aim": game.aim(origin[0] + Double.parseDouble(f[2]), origin[1] + Double.parseDouble(f[3]),
                    origin[2] + Double.parseDouble(f[4])); break;
            case "hold": game.hold(stack(f[2])); break;
            case "use":
                if (f.length > 6) {
                    game.hold(stack(f[6]));
                }
                said.append(' ').append(game.use(x(f, 2), y(f, 3), z(f, 4), Integer.parseInt(f[5])));
                break;
            case "sneakuse": // a use with the sneak key held, as sneaking and right-clicking does
                if (f.length > 6) {
                    game.hold(stack(f[6]));
                }
                game.sneak(true);
                said.append(' ').append(game.use(x(f, 2), y(f, 3), z(f, 4), Integer.parseInt(f[5])));
                game.sneak(false);
                break;
            case "interact":
                if (f.length > 5) {
                    game.hold(stack(f[5]));
                }
                said.append(' ').append(game.interact(origin[0] + Double.parseDouble(f[2]), origin[1]
                        + Double.parseDouble(f[3]), origin[2] + Double.parseDouble(f[4])));
                break;
            case "useitem": // = uses the stack in hand as it is (a backpack keeps what it holds)
                if (!f[2].equals("=")) {
                    game.hold(stack(f[2]));
                }
                game.useItem();
                break;
            case "mine":
                if (!f[6].equals("=")) { // = mines with the stack in hand as it is (a drill keeps its charge)
                    game.hold(stack(f[6]));
                }
                mining = new int[] {x(f, 2), y(f, 3), z(f, 4), Integer.parseInt(f[5])};
                game.startMining(mining[0], mining[1], mining[2], mining[3]);
                break;
            case "letgo": mining = null; game.stopMining(); break;
            case "put": said.append(' ').append(game.put(x(f, 2), y(f, 3), z(f, 4), Integer.parseInt(f[5]), stack(f[6])));
                break;
            case "give": game.give(Integer.parseInt(f[2]), stack(f[3])); break;
            case "enchant": game.enchant(Integer.parseInt(f[2]), Integer.parseInt(f[3]), Integer.parseInt(f[4])); break;
            case "cursor": game.cursor(stack(f[2])); break;
            case "click": game.click(Integer.parseInt(f[2]), Integer.parseInt(f[3]), f.length > 4 && f[4].equals("1")); break;
            case "close": game.closeScreen(); break;
            case "button": said.append(' ').append(game.button(Integer.parseInt(f[2]))); break;
            case "mouse": said.append(' ').append(game.mouse(Integer.parseInt(f[2]), Integer.parseInt(f[3]),
                    Integer.parseInt(f[4]))); break;
            case "key": said.append(' ').append(game.typeKey(Integer.parseInt(f[2]), (char) Integer.parseInt(f[3]))); break;
            case "type":
                for (char c : f[2].replace("%20", " ").replace("%0D", "\r").toCharArray()) {
                    said.append(' ').append(game.typeKey(c == '\r' ? 28 : 0, c));
                }
                break;
            case "push":
                said.append(' ').append(game.push(origin[0] + Double.parseDouble(f[2]), origin[1] + Double.parseDouble(f[3]),
                        origin[2] + Double.parseDouble(f[4]), Double.parseDouble(f[5]), Double.parseDouble(f[6]),
                        Double.parseDouble(f[7])));
                break;
            case "drop":
                game.drop(origin[0] + Double.parseDouble(f[2]), origin[1] + Double.parseDouble(f[3]),
                        origin[2] + Double.parseDouble(f[4]), stack(f[5]));
                break;
            case "spawn": // a name with spaces (Thaumcraft's "Brainy Zombie") is written with %20 for each
                said.append(' ').append(game.spawn(f[2].replace("%20", " "), origin[0] + Double.parseDouble(f[3]),
                        origin[1] + Double.parseDouble(f[4]), origin[2] + Double.parseDouble(f[5])));
                break;
            case "select": game.select(Integer.parseInt(f[2])); break;
            case "attack":
                said.append(' ').append(game.attack(origin[0] + Double.parseDouble(f[2]), origin[1]
                        + Double.parseDouble(f[3]), origin[2] + Double.parseDouble(f[4])));
                break;
            case "heal": game.heal(Integer.parseInt(f[2])); break;
            case "press": game.key(Integer.parseInt(f[2]), true); break;
            case "release": game.key(Integer.parseInt(f[2]), false); break;
            case "wheel": game.wheel(Integer.parseInt(f[2])); break;
            case "seed": seed = Long.parseLong(f[2]); game.seed(seed); break;
            case "time": game.setTime(Long.parseLong(f[2])); break;
            case "difficulty": game.difficulty(Integer.parseInt(f[2])); break;
            default: throw new IllegalArgumentException("case step: " + String.join(" ", f));
        }
        game.print(said.toString());
    }

    private int x(String[] f, int i) {
        return origin[0] + Integer.parseInt(f[i]);
    }

    private int y(String[] f, int i) {
        return origin[1] + Integer.parseInt(f[i]);
    }

    private int z(String[] f, int i) {
        return origin[2] + Integer.parseInt(f[i]);
    }

    /** {@code id[:damage][*count]}, or {@code -} for none. */
    static int[] stack(String spec) {
        if (spec.equals("-")) {
            return null;
        }
        int star = spec.indexOf('*');
        int count = star < 0 ? 1 : Integer.parseInt(spec.substring(star + 1));
        String[] item = (star < 0 ? spec : spec.substring(0, star)).split(":");
        return new int[] {Integer.parseInt(item[0]), item.length > 1 ? Integer.parseInt(item[1]) : 0, count};
    }
}
