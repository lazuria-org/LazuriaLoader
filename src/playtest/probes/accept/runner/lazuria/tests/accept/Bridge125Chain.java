package lazuria.tests.accept;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.BiConsumer;
import java.util.stream.Stream;

/**
 * Forestry fed by BuildCraft on a host ({@code scene=chain}): the guest places a chest, puts 16 saplings in it from
 * the host's container, lays a wooden and a cobblestone pipe into a Forestry fermenter, and powers the wooden pipe
 * with a redstone engine lit by a torch, east of its spot. Checked against the original 1.2.5 game: the host's saved
 * fermenter and chest hold what the oracle case {@code integ.mp-chain} ends with in single player on the original
 * (its trace under {@code $ORACLE125_HOME/traces}), once the pipe has moved the saplings.
 */
record Bridge125Chain(int chest, int wood, int cobble, int fermenter, int engine) implements Bridge125Scenes {
    static Bridge125Chain of(String[] args) {
        return new Bridge125Chain(Bridge125Host.option(args, "chest", 54), Bridge125Host.option(args, "wood", 4306),
                Bridge125Host.option(args, "cobble", 4307), Bridge125Host.option(args, "fermenter", 205),
                Bridge125Host.option(args, "engine", 161));
    }

    @Override
    public List<String> script(Bridge125Host.Spot s) {
        int g = s.ground();
        int x = s.x();
        int z = s.z();
        return List.of("200 hold " + chest, Bridge125Host.use(202, x + 1, g, z), "210 hold " + wood,
                Bridge125Host.use(212, x + 2, g, z), "220 hold " + cobble, Bridge125Host.use(222, x + 3, g, z),
                "230 hold " + fermenter, Bridge125Host.use(232, x + 4, g, z), "240 select 8",
                Bridge125Host.use(242, x + 1, g + 1, z), "250 clickitem 6 0 1 first", "260 close",
                "270 hold " + engine, Bridge125Host.use(272, x + 2, g, z + 1), "280 hold 76",
                Bridge125Host.use(282, x + 3, g, z + 1));
    }

    /**
     * The guest's saved inventory emptied before the scene: a pack's first join fills the hotbar with its own kit
     * (as in a mix of packs), and the host's gives then land outside the hotbar, where no hold reaches them.
     */
    @Override
    public void prepare(Path world) throws java.io.IOException {
        PlayerFile.inventory(world.resolve("players/" + Bridge125Host.GUEST + ".dat"), List.of());
    }

    @Override
    public List<String> gives() {
        return List.of(chest + " 1", wood + " 1", cobble + " 1", fermenter + " 1", engine + " 1", "76 1", "6 16");
    }

    /** Long enough for the pipe to move the saplings, as the oracle case's 2400 ticks are. */
    @Override
    public int length() {
        return 2700;
    }

    /** The pipes, the fermenter and the engine and torch south of them. */
    @Override
    public int[] footprint() {
        return new int[] {-2, 4, 1};
    }

    /** The fermenter and the chest are the host's own state; compared with the original's below. */
    @Override
    public boolean clientCopies() {
        return false;
    }

    @Override
    public void check(AcceptInputs in, Path world, String guestLoader, Bridge125Host.Spot s,
            BiConsumer<Boolean, String> expect) throws Exception {
        Object box = Bridge125Host.Spot.tile(in, world, s.x() + 1, s.ground() + 1, s.z());
        Object machine = Bridge125Host.Spot.tile(in, world, s.x() + 4, s.ground() + 1, s.z());
        System.out.println("bridge125 host: the host saved the chest " + box);
        System.out.println("bridge125 host: the host saved the fermenter " + machine);
        Map<String, Integer> original = original();
        System.out.println("bridge125 host: the original ends with " + original);
        Object inside = machine instanceof Map ? ((Map<?, ?>) machine).get("Machine") : null;
        expect.accept(original.get("chest") == count(box instanceof Map ? ((Map<?, ?>) box).get("Items") : null, 6),
                "the host's chest holds the saplings the original's holds: " + box);
        expect.accept(original.get("fermenter") == count(inside instanceof Map ? ((Map<?, ?>) inside).get("Items")
                : null, 6), "the host's fermenter holds the saplings the original's holds: " + machine);
    }

    /** The saplings of a saved inventory's list. */
    private static int count(Object items, int id) {
        int total = 0;
        for (Object o : items instanceof List ? (List<?>) items : List.of()) {
            Map<?, ?> stack = (Map<?, ?>) o;
            // a StationAPI world names a game item (stationapi:id=minecraft:sapling) where Beta saves its number
            Object own = stack.get("id");
            boolean is = own instanceof Number ? ((Number) own).intValue() == id
                    : id == 6 && "minecraft:sapling".equals(stack.get("stationapi:id"));
            total += is ? ((Number) stack.get("Count")).intValue() : 0;
        }
        return total;
    }

    /** The saplings in the chest and the fermenter at the end of the original's play of {@code integ.mp-chain}. */
    private static Map<String, Integer> original() throws Exception {
        Path cases = Path.of(AcceptInputs.env("ORACLE125_HOME", System.getProperty("user.home") + "/.cache/oracle125"),
                "traces", "integ.mp-chain");
        Path trace;
        try (Stream<Path> runs = Files.list(cases)) {
            trace = runs.map(r -> r.resolve("a.txt")).filter(Files::exists).max((a, b) -> Long.compare(
                    a.toFile().lastModified(), b.toFile().lastModified())).orElseThrow(() -> new IllegalStateException(
                    "play the oracle case integ.mp-chain first"));
        }
        Map<Integer, Map<String, String>> samples = TraceCompare.read(trace);
        Map<String, String> last = samples.get(((java.util.TreeMap<Integer, Map<String, String>>) samples).lastKey());
        Map<String, Integer> out = new TreeMap<>(Map.of("chest", 0, "fermenter", 0));
        for (Map.Entry<String, String> fact : last.entrySet()) {
            String key = fact.getKey();
            String where = key.startsWith("T 1,0,0 Items/") ? "chest" : key.startsWith("T 4,0,0 Machine/Items/")
                    ? "fermenter" : null;
            if (where != null && key.endsWith("/id") && fact.getValue().equals("\"tile.sapling\"")) {
                String count = last.get(key.substring(0, key.length() - 2) + "Count");
                out.merge(where, Integer.parseInt(count.substring(0, count.length() - 1)), Integer::sum);
            }
        }
        return out;
    }
}
