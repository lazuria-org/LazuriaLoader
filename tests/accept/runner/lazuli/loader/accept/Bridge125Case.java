package lazuli.loader.accept;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

/**
 * An oracle case played by a guest on a host ({@code scene=case case=<file>}): the case's mods and the original's
 * configuration (so the same ids) on both, the guest's saved inventory laid out with what the case places and puts
 * (a block by its item and metadata, each put stack in a slot of its own), and each step played as a player plays it:
 * a {@code set} placed from the hotbar on the block below, a {@code use} with the item in hand, a {@code put} through
 * the block's opened screen. A player plays one step at a time, so a step can come later than the case says; the
 * steps after it keep their distance from it (a coke oven's bricks form it a while before its coal goes in). The
 * case's origin is where the guest stands minus the case's first {@code tp}. Checked
 * by {@link Bridge125CaseCheck} against the original playing the case as the guest played it. Steps a player cannot play the same way (a block
 * in the ground or in the air, a thrown item, a pushed cart, a mod's own screen) make the case refuse to play.
 */
record Bridge125Case(Path file, List<String[]> steps, int[] box, int ticks, int[] offset, Map<String, Integer> hotbar,
        Map<Integer, Integer> mains, Map<Integer, int[]> against) implements Bridge125Scenes {
    /** The hotbar slot kept empty, for opening a block's screen with an empty hand. */
    static final int EMPTY = 8;

    static Bridge125Case of(String[] args) throws IOException {
        Path file = Path.of(Bridge125Host.text(args, "case", "")).toAbsolutePath();
        List<String[]> steps = new ArrayList<>();
        int[] box = {-3, -1, -3, 3, 3, 3};
        int ticks = 200;
        double[] tp = {0.5, -1.5};
        for (String raw : Files.readAllLines(file, StandardCharsets.UTF_8)) {
            String line = raw.contains("#") && !raw.startsWith("tolerate") ? raw.substring(0, raw.indexOf('#')) : raw;
            String[] f = line.trim().split("\\s+");
            if (f[0].equals("box")) {
                for (int i = 0; i < 6; i++) {
                    box[i] = Integer.parseInt(f[i + 1]);
                }
            } else if (f[0].equals("ticks")) {
                ticks = Integer.parseInt(f[1]);
            } else if (f[0].startsWith("@")) {
                if (f[1].equals("tp") && steps.stream().noneMatch(s -> s[1].equals("tp"))) {
                    tp = new double[] {Double.parseDouble(f[2]), Double.parseDouble(f[4])};
                }
                steps.add(f);
            }
        }
        Map<String, Integer> hotbar = new LinkedHashMap<>();
        Map<Integer, Integer> mains = new LinkedHashMap<>();
        java.util.Set<String> placed = new java.util.HashSet<>();
        Map<Integer, int[]> against = new LinkedHashMap<>();
        for (int i = 0; i < steps.size(); i++) {
            String[] s = steps.get(i);
            switch (s[1]) {
                case "set" -> {
                    int[] on = against(placed, Integer.parseInt(s[2]), Integer.parseInt(s[3]), Integer.parseInt(s[4]));
                    if (on == null) {
                        throw new IllegalArgumentException(file.getFileName() + " cannot play on a host: a player"
                                + " places no block with nothing under or beside it: " + String.join(" ", s));
                    }
                    against.put(i, on);
                    placed.add(s[2] + "," + s[3] + "," + s[4]);
                    hotbar.merge(s[5] + ":" + s[6], 1, Integer::sum);
                }
                case "use" -> {
                    if (s.length > 6 && !s[6].equals("-")) {
                        hotbar.merge(itemKey(s[6]), 1, Integer::sum);
                    }
                }
                case "put" -> mains.put(i, 9 + mains.size());
                case "tp" -> { }
                default -> throw new IllegalArgumentException(file.getFileName() + " cannot play on a host: a player"
                        + " has no step " + String.join(" ", s));
            }
        }
        if (hotbar.size() > EMPTY || mains.size() > 27) {
            throw new IllegalArgumentException(file.getFileName() + " needs more slots than a player has");
        }
        int[] offset = {-(int) Math.floor(tp[0]), -(int) Math.floor(tp[1])};
        return new Bridge125Case(file, steps, box, ticks, offset, hotbar, mains, against);
    }

    /**
     * The block a player places a block at {@code x y z} against, and the face: the ground under the origin's level,
     * else a block the case placed before under it, else beside it ({@code {dx, dy, dz, face}}); null when none.
     */
    static int[] against(java.util.Set<String> placed, int x, int y, int z) {
        if (y == 0 || y > 0 && placed.contains(x + "," + (y - 1) + "," + z)) {
            return new int[] {0, -1, 0, 1};
        }
        int[][] sides = {{0, 0, 1, 2}, {0, 0, -1, 3}, {1, 0, 0, 4}, {-1, 0, 0, 5}}; // the neighbour, the face hit
        for (int[] d : sides) {
            if (y > 0 && placed.contains((x + d[0]) + "," + y + "," + (z + d[2]))) {
                return d;
            }
        }
        return null;
    }

    /** {@code id:damage} of a stack text ({@code id[:damage][*count]}). */
    static String itemKey(String spec) {
        String item = spec.contains("*") ? spec.substring(0, spec.indexOf('*')) : spec;
        return item.contains(":") ? item : item + ":0";
    }

    static int count(String spec) {
        return spec.contains("*") ? Integer.parseInt(spec.substring(spec.indexOf('*') + 1)) : 1;
    }

    String name() {
        return file.getFileName().toString().replace(".case", "");
    }

    /** The guest's saved inventory: {@code {slot, id, damage, count}}. */
    List<int[]> inventory() {
        List<int[]> out = new ArrayList<>();
        int slot = 0;
        for (Map.Entry<String, Integer> held : hotbar.entrySet()) {
            String[] id = held.getKey().split(":");
            out.add(new int[] {slot++, Integer.parseInt(id[0]), Integer.parseInt(id[1]), held.getValue()});
        }
        for (Map.Entry<Integer, Integer> put : mains.entrySet()) {
            String spec = steps.get(put.getKey())[6];
            String[] id = itemKey(spec).split(":");
            out.add(new int[] {put.getValue(), Integer.parseInt(id[0]), Integer.parseInt(id[1]), count(spec)});
        }
        return out;
    }

    @Override
    public void prepare(Path world) throws IOException {
        PlayerFile.inventory(world.resolve("players/" + Bridge125Host.GUEST + ".dat"), inventory());
    }

    @Override
    public List<String> script(Bridge125Host.Spot s) {
        List<String> out = new ArrayList<>();
        int[] o = origin(s);
        int at = 0;
        int late = 0; // how much later than the case the player is: a step keeps its distance from the one before
        List<String> held = new ArrayList<>(hotbar.keySet());
        for (int i = 0; i < steps.size(); i++) {
            String[] f = steps.get(i);
            int due = 200 + Integer.parseInt(f[0].substring(1)) + late;
            late += Math.max(0, at - due);
            at = Math.max(due, at);
            int x = o[0] + (f.length > 2 && !f[1].equals("tp") ? Integer.parseInt(f[2]) : 0);
            int y = o[1] + (f.length > 3 && !f[1].equals("tp") ? Integer.parseInt(f[3]) : 0);
            int z = o[2] + (f.length > 4 && !f[1].equals("tp") ? Integer.parseInt(f[4]) : 0);
            switch (f[1]) {
                case "set" -> {
                    int[] on = against.get(i);
                    out.add(at + " select " + held.indexOf(f[5] + ":" + f[6]));
                    out.add((at + 1) + " use " + (x + on[0]) + " " + (y + on[1]) + " " + (z + on[2]) + " " + on[3]);
                    at += 3;
                }
                case "use" -> {
                    boolean empty = f.length <= 6 || f[6].equals("-");
                    out.add(at + " select " + (empty ? EMPTY : held.indexOf(itemKey(f[6]))));
                    out.add((at + 1) + " use " + x + " " + y + " " + z + " " + f[5]);
                    at += 3;
                }
                case "put" -> {
                    int slot = mains.get(i);
                    out.add(at + " select " + EMPTY);
                    out.add((at + 1) + " use " + x + " " + y + " " + z + " 1");
                    out.add((at + 10) + " clickat player " + slot + " 0");
                    out.add((at + 14) + " clickat block " + f[5] + " 0");
                    out.add((at + 18) + " clickat player " + slot + " 0");
                    out.add((at + 22) + " close");
                    at += 25;
                }
                default -> { // tp: the guest already stands where the case's player first stood
                }
            }
        }
        return out;
    }

    /** The case's origin on the host: the spot plus the offset that puts the case's first stand on the spot. */
    int[] origin(Bridge125Host.Spot s) {
        return new int[] {s.x() + offset[0], s.ground() + 1, s.z() + offset[1]};
    }

    @Override
    public List<String> gives() {
        return List.of();
    }

    /** The case's box, as ground east and south of the spot. */
    @Override
    public int[] footprint() {
        return new int[] {box[0] + offset[0], box[3] + offset[0], box[2] + offset[1], box[5] + offset[1]};
    }

    /** The case's length, and a tail for how much later than the case's ticks a player plays its steps. */
    @Override
    public int length() {
        return ticks + 200 + 25 * mains.size() + 3 * steps.size();
    }

    @Override
    public boolean clientCopies() {
        return false;
    }

    @Override
    public List<Path> mods(Path folder) throws IOException {
        return Oracle125.mods(file);
    }

    @Override
    public void check(AcceptInputs in, Path world, String guestLoader, Bridge125Host.Spot s,
            BiConsumer<Boolean, String> expect) throws Exception {
        new Bridge125CaseCheck(this, in, world, origin(s)).check(expect);
    }
}
