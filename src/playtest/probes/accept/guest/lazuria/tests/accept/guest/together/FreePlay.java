package lazuria.tests.accept.guest.together;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import lazuria.multiplayer.game.server.Host;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.Entity;
import net.minecraft.inventory.Inventory;

/**
 * Guests that play as they like ({@code guests125 --play=free}): on a floor of their own each does one thing after
 * another by chance ({@link Roamer}), with the things the pack's recipes make or use ({@code accept.stock}, an export's
 * {@code recipes.tsv}), for {@code accept.ticks} ticks from {@code accept.seed}. No original says what must follow, so
 * what must always hold is asked: a click neither makes nor loses an item, each guest sees what the host holds and the
 * blocks it has, nothing 1.2.5's own game adds is there, and neither side throws. The floor is cleared every
 * {@link #SCENE} ticks. What does not hold is told once for each kind, with the acts before it. At its end the floor and
 * what each guest holds are written down ({@code accept.kept}); with {@code accept.again} the host was started again on
 * the saved world, which must have both.
 */
final class FreePlay implements HostSide.Play {
    static final int Y = Script.Y;
    /** The floor reaches this far from the world's centre. */
    static final int REACH = 11;
    private static final int SCENE = 1500;
    /** Every so many ticks all rest for {@link #QUIET}, and each guest's view is compared. */
    private static final int CHECK = 60;
    private static final int QUIET = 6;
    final Host host;
    final Random random;
    final HostedGame world;
    final List<int[]> stock = new ArrayList<>();
    private final List<Roamer> guests = new ArrayList<>();
    private final Set<Integer> foreign = new HashSet<>();
    private final Map<String, Integer> told = new LinkedHashMap<>();
    private final Map<String, String> suspects = new TreeMap<>();
    private final Map<String, String> held = new TreeMap<>();
    private final Set<String> listed = new HashSet<>();
    private final long ticks = Long.getLong("accept.ticks", 6000);
    private long now;
    private int compared;
    private long slowest;
    private long began = System.nanoTime();
    private List<String> end = new ArrayList<>();

    FreePlay(Host host, List<Mate> mates) throws IOException {
        this.host = host;
        random = new Random(Long.getLong("accept.seed", 1));
        world = new HostedGame(host, mates.get(0));
        world.speed(Float.parseFloat(System.getProperty("scenario.speed", "1")));
        numbers();
        stock();
        if (Boolean.getBoolean("accept.again")) {
            again();
        } else {
            clear();
        }
        for (Mate mate : mates) {
            guests.add(new Roamer(this, mate));
        }
        for (String pair : lazuria.tests.accept.guest.Slots.wrong()) {
            found("a block's number is another item's", pair, null);
        }
    }

    /** The numbers of 1.2.5's own blocks and items, which must not be met. */
    private void numbers() {
        try {
            for (Object number : (Set<?>) Class.forName("lazuria.mods.bridge125.api.era.Vanilla").getMethod("numbers")
                    .invoke(null)) {
                foreign.add((Integer) number);
            }
        } catch (ReflectiveOperationException none) {
            System.out.println("PLAY note no 1.2.5 bridge here: " + none);
        }
    }

    /** What the recipes make and use, each once; a stack of any damage is given at 0. */
    private void stock() throws IOException {
        Set<String> seen = new HashSet<>();
        Set<Integer> none = new java.util.TreeSet<>();
        for (String line : Files.readAllLines(Paths.get(System.getProperty("accept.stock")), StandardCharsets.UTF_8)) {
            String[] f = line.split("\t");
            for (String stack : f.length < 3 || f[0].equals("mod") ? new String[0] : (f[1] + " " + f[2]).split(" ")) {
                String[] s = stack.split("[:x]");
                if (s.length < 3) {
                    continue;
                }
                int[] one = {Integer.parseInt(s[0]), Math.max(0, Integer.parseInt(s[1])), 1};
                if (net.minecraft.item.Item.BY_ID[one[0]] == null) {
                    none.add(one[0]);
                } else if (!foreign.contains(one[0])
                        && seen.add(one[0] + ":" + one[1])) {
                    one[2] = Math.min(16, HostedGame.stack(one).getMaxSize());
                    stock.add(one);
                }
            }
        }
        System.out.println("PLAY note " + stock.size() + " kinds of thing to play with, seed "
                + Long.getLong("accept.seed", 1) + "; numbers of the stock that are no item here: " + none);
    }

    @Override
    public boolean tick() throws IOException {
        long start = System.nanoTime();
        now++;
        for (Roamer guest : guests) {
            guest.tick();
        }
        world.calm();
        if (now % SCENE == 0 && now + SCENE / 2 < ticks) { // what stands at the end is asked for once the world is opened again
            guests.forEach(Roamer::rest);
            clear();
        }
        boolean quiet = now % CHECK >= CHECK - QUIET;
        if (!quiet) {
            guests.forEach(Roamer::act);
        } else if (now % CHECK == CHECK - 1) {
            check();
        }
        slowest = Math.max(slowest, System.nanoTime() - start);
        if (now % 1000 == 0) {
            System.out.println("PLAY note tick " + now + ": " + (System.nanoTime() - began) / 1_000_000_000L + " s, "
                    + compared + " views compared, slowest tick " + slowest / 1_000_000L + " ms, "
                    + host.world.entities.size() + " entities, " + host.world.blockEntities.size() + " block entities");
            slowest = 0;
        }
        if (now < ticks && guests.stream().anyMatch(guest -> !guest.lost)) {
            return false;
        }
        for (Object e : host.world.entities.toArray()) { // the host ticks on until it stops: nothing is left to pick up
            if (e instanceof net.minecraft.entity.ItemEntity) {
                ((Entity) e).remove();
            }
        }
        List<String> kept = new ArrayList<>(floor());
        for (Roamer guest : guests) {
            if (!guest.away()) {
                kept.add(guest.name() + " " + HostedGame.held(guest.mate.player()));
            }
        }
        Files.write(Paths.get(System.getProperty("accept.kept")), kept, StandardCharsets.UTF_8);
        end = floor();
        guests.forEach(guest -> System.out.println("PLAY note at the end " + guest.name() + " after " + guest.lately()));
        told.forEach((kind, times) -> System.out.println("PLAY note " + times + " times: " + kind));
        if (compared < now / CHECK * guests.size() / 4) {
            Script.fail("the guests were hardly there: " + compared + " views compared");
        }
        Script.ok(now + " ticks played by " + guests.size() + " guests, " + compared + " views compared");
        return true;
    }

    /** What changes on the floor between the play's end and the host's stop is no loss of the save's. */
    @Override
    public void after() {
        List<String> now = floor();
        for (String block : end) {
            if (!now.contains(block)) {
                System.out.println("PLAY note after the end, before the save: " + block + " is another or gone");
            }
        }
        end = now;
        System.out.println("PLAY note after the end, a tick: " + now.size() + " blocks");
    }

    /** Each block that stands on the floor, and how many items it holds. */
    private List<String> floor() {
        List<String> out = new ArrayList<>();
        for (int y = Y; y < Y + 7; y++) {
            for (int x = -REACH; x <= REACH; x++) {
                for (int z = -REACH; z <= REACH; z++) {
                    if (world.block(x, y, z) == 0) {
                        continue;
                    }
                    Object entity = host.world.getBlockEntity(x, y, z);
                    long items = 0;
                    for (int i = 0; entity instanceof Inventory && i < ((Inventory) entity).getSize(); i++) {
                        items += ((Inventory) entity).getItem(i) == null ? 0 : ((Inventory) entity).getItem(i).size;
                    }
                    out.add("block " + x + " " + y + " " + z + " " + world.block(x, y, z) + ":" + world.meta(x, y, z) + " "
                            + (entity == null ? "-" : entity.getClass().getSimpleName()) + " " + items + " "
                            + world.blockName(world.block(x, y, z)));
                }
            }
        }
        return out;
    }

    /** The world was closed and opened: what stands there now beside what was written down. */
    private void again() throws IOException {
        Map<String, String> was = new TreeMap<>();
        for (String line : Files.readAllLines(Paths.get(System.getProperty("accept.kept")), StandardCharsets.UTF_8)) {
            String[] f = line.split(" ", line.startsWith("block ") ? 5 : 2);
            if (f.length == 5) {
                was.put(f[1] + " " + f[2] + " " + f[3], f[4]);
            } else {
                held.put(f[0], f[1]);
            }
        }
        int same = 0;
        List<String> stands = new ArrayList<>();
        lazuria.multiplayer.game.world.ChunkResidency.loadingWhile(() -> { // a chunk no one has loaded yet reads as air
            for (int x = -1; x <= 0; x++) {
                for (int z = -1; z <= 0; z++) {
                    host.world.getChunkSource().loadChunk(x, z);
                }
            }
            stands.addAll(floor());
        });
        for (String line : stands) {
            String[] f = line.split(" ", 5);
            String before = was.remove(f[1] + " " + f[2] + " " + f[3]);
            boolean kept = f[4].equals(before) || liquid(f[4]) && before != null && liquid(before);
            same += kept ? 1 : 0;
            if (!kept) {
                found("opened again, a block is another", f[1] + " " + f[2] + " " + f[3] + ": " + before + ", now " + f[4], null);
            }
        }
        was.values().removeIf(FreePlay::liquid);
        was.forEach((at, before) -> found("opened again, a block is gone", at + ": " + before, null));
        java.nio.file.Path folder = host.settings.gameDir;
        if (Files.exists(folder.resolve("resolver-ids.last.txt"))) { // mods of one ecosystem alone keep no record
            Set<String> before = new java.util.TreeSet<>(Files.readAllLines(folder.resolve("resolver-ids.last.txt"), StandardCharsets.UTF_8));
            before.removeAll(Files.readAllLines(folder.resolve("resolver-ids.txt"), StandardCharsets.UTF_8));
            before.forEach(number -> found("opened again, a number is no longer its mod's", number, null));
        }
        System.out.println("PLAY note opened again: " + same + " blocks as they were");
        if (same == 0) {
            found("opened again, nothing stood there to compare", "the floor was empty", null);
        }
    }

    /** Water or lava, which flows on until the host stops. */
    private static boolean liquid(String block) {
        int id = Integer.parseInt(block.substring(0, block.indexOf(':')));
        return id >= 8 && id <= 11;
    }

    /** What the item list of a guest's client shows ({@code all kept-out}). */
    void listed(Roamer guest, String shown) {
        if (Integer.parseInt(shown.split(" ")[0]) > 20000) {
            found("the item list repeats itself", shown, guest);
        }
        if (!shown.endsWith(" 0")) {
            found("the item list shows what is kept out of the game", shown, guest);
        } else if (listed.add(guest.name())) {
            System.out.println("PLAY note " + guest.name() + "'s item list shows " + shown.split(" ")[0] + " items, none kept out");
        }
    }

    /** A guest came into the world opened again: it holds what it left with. */
    void back(Roamer guest) {
        String before = held.remove(guest.name());
        String now = HostedGame.held(guest.mate.player());
        if (before != null && !before.equals(now)) {
            found("opened again, a guest holds something else", before + ", now " + now, guest);
        }
    }

    /** What the play finds: each kind is told three times in full, then only counted. */
    void found(String kind, String what, Roamer by) {
        if (told.merge(kind, 1, Integer::sum) <= 3) {
            Script.fail(kind + ": " + what + " [tick " + now + (by == null ? "" : ", " + by.name() + " after "
                    + by.lately()) + "]");
        }
    }

    private void check() {
        Map<String, String> before = new TreeMap<>(suspects);
        suspects.clear();
        for (String item : host.conservation.totals().keySet()) {
            if (foreign.contains(Integer.parseInt(item.split("[: ]")[0]))) {
                found("an item of 1.2.5's own", item + " " + world.itemName(Integer.parseInt(item.split("[: ]")[0]), 0), null);
            }
        }
        for (Roamer guest : guests) {
            if (guest.away()) {
                continue;
            }
            compared++;
            guest.guarded("seen", () -> {
                String other = guest.sees();
                if (other != null) {
                    suspect(before, guest, "a guest sees another " + other.split(" ")[0], other);
                }
                for (int y = Y - 1; y < Y + 7; y++) {
                    blocks(before, guest, y);
                }
            });
        }
    }

    private void blocks(Map<String, String> before, Roamer guest, int y) {
        String[] shown = guest.mate.act("blocks " + -REACH + " " + y + " " + -REACH + " " + REACH).split(" ");
        int i = 0;
        for (int x = -REACH; x <= REACH; x++) {
            for (int z = -REACH; z <= REACH; z++) {
                int id = world.block(x, y, z);
                String here = id + ":" + world.meta(x, y, z);
                if (foreign.contains(id)) {
                    found("a block of 1.2.5's own", here + " " + world.blockName(id) + " at " + x + " " + y + " " + z, guest);
                }
                // cactus and reeds count their growth unseen: the game tells none of its listeners
                boolean grows = (id == 81 || id == 83) && shown[i].startsWith(id + ":");
                if (!here.equals(shown[i]) && !grows) {
                    suspect(before, guest, "a guest sees another block " + world.blockName(id), x + " " + y + " " + z + " "
                            + here + " shown as " + shown[i]);
                }
                i++;
            }
        }
    }

    /**
     * What differs is told once it differs the same way at three checks, 120 ticks: a change may be on its way, and
     * Beta's client shows a block it set itself for 80 ticks when the host never answers.
     */
    private void suspect(Map<String, String> before, Roamer guest, String kind, String what) {
        String key = guest.name() + " " + kind + " " + what;
        String checks = "I" + before.getOrDefault(key, "");
        suspects.put(key, checks);
        if (checks.length() == 2) {
            System.out.println("PLAY note at two checks " + kind + ": " + what + " [tick " + now + ", " + guest.name()
                    + " after " + guest.lately() + "]");
        } else if (checks.length() == 3) {
            found(kind, what, guest);
        }
    }

    /** Everything the guests built and dropped goes, contents first, and the floor is laid anew. */
    private void clear() {
        for (Object o : host.world.blockEntities.toArray()) {
            for (int i = 0; o instanceof Inventory && i < ((Inventory) o).getSize(); i++) {
                ((Inventory) o).setItem(i, null);
            }
            ((BlockEntity) o).markDirty();
        }
        int far = REACH + 6;
        for (int y = 126; y >= Y - 12; y--) {
            for (int x = -far; x <= far; x++) {
                for (int z = -far; z <= far; z++) {
                    boolean rim = Math.max(Math.abs(x), Math.abs(z)) == REACH + 1 && y < Y + 3; // nothing rolls off
                    int id = Math.max(Math.abs(x), Math.abs(z)) <= REACH && y == Y - 1 || rim && y >= Y - 1 ? 1 : 0;
                    if (world.block(x, y, z) != id) {
                        world.setBlock(x, y, z, id, 0);
                    }
                }
            }
        }
        for (Object e : host.world.entities.toArray()) {
            if (!(e instanceof net.minecraft.entity.mob.player.PlayerEntity)) {
                ((Entity) e).remove();
            }
        }
    }
}
