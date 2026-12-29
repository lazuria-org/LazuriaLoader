package lazuria.tests.accept.guest.together;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import lazuria.multiplayer.game.server.Host;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.inventory.slot.InventorySlot;
import net.minecraft.item.ItemStack;

/**
 * A play of several guests written as acts and rests, on a stone floor of its own at the world's centre: what it
 * finds goes to the log as {@code PLAY ok ...} and {@code PLAY FAIL ...} lines, which the runner counts.
 */
abstract class Script implements HostSide.Play {
    static final int Y = 100;
    final Host host;
    final List<Mate> mates;
    final HostedGame world;
    private final Deque<Act> acts = new ArrayDeque<>();
    /** Where acts added by a running act go: before those already waiting, in the order they were added. */
    private List<Act> added;
    private int rest;
    private int waited;

    interface Act {
        void run() throws IOException;
    }

    /** A condition a rest ends on. */
    interface Until {
        boolean met() throws IOException;
    }

    Script(Host host, List<Mate> mates) {
        this.host = host;
        this.mates = mates;
        world = new HostedGame(host, mates.get(0));
        world.speed(Float.parseFloat(System.getProperty("scenario.speed", "1")));
    }

    @Override
    public final boolean tick() throws IOException {
        for (Mate mate : mates) {
            mate.tick();
            watch(mate);
        }
        world.calm();
        everyTick();
        if (rest > 0) {
            rest--;
        }
        while (rest == 0 && !acts.isEmpty()) {
            Act act = acts.poll();
            added = new ArrayList<>();
            act.run();
            for (int i = added.size() - 1; i >= 0; i--) {
                acts.addFirst(added.get(i));
            }
            added = null;
        }
        return rest == 0 && acts.isEmpty();
    }

    /** For a play that measures: at each tick, whatever it waits for. */
    void everyTick() {
    }

    private final java.util.Map<Mate, Deque<String>> lately = new java.util.HashMap<>();

    /** Tells of a guest that is hurt, with its last ticks: a play that hurts nobody must not go on with a dead guest. */
    private void watch(Mate mate) {
        if (mate.gone()) {
            lately.remove(mate);
            return;
        }
        lazuria.multiplayer.game.guest.GuestPlayer p = mate.player();
        Deque<String> ticks = lately.computeIfAbsent(mate, k -> new ArrayDeque<>());
        String before = ticks.peekLast();
        ticks.add(p.health + " at " + p.x + "," + p.y + "," + p.z + " fall " + p.fallDistance + (p.onGround ? " stands" : "")
                + " on " + host.world.getBlock((int) Math.floor(p.x), (int) Math.floor(p.y) - 1, (int) Math.floor(p.z)));
        if (ticks.size() > 12) {
            ticks.poll();
        }
        if (before != null && p.health < Integer.parseInt(before.substring(0, before.indexOf(' ')))) {
            System.out.println("PLAY note " + mate.name + " is hurt" + (p.isOnFire() ? ", burning" : "")
                    + (p.isInWall() ? ", its head in block " + p.world.getBlock((int) Math.floor(p.x),
                            (int) Math.floor(p.y + p.getEyeHeight()), (int) Math.floor(p.z)) : "")
                    + ", its last ticks: " + String.join(" | ", ticks));
        }
    }

    final void then(Act act) {
        if (added == null) {
            acts.add(act);
        } else {
            added.add(act);
        }
    }

    final void rest(int ticks) {
        then(() -> rest = ticks);
    }

    /** Rests until the condition holds, {@code most} ticks at most; then {@code late} runs when it never did. */
    final void until(int most, Until until, Act late) {
        then(() -> {
            waited = 0;
            poll(most, until, late);
        });
    }

    private void poll(int most, Until until, Act late) {
        then(() -> {
            if (until.met()) {
                return;
            }
            if (waited++ >= most) {
                late.run();
                return;
            }
            rest = 1;
            poll(most, until, late);
        });
    }

    /** The guest comes in and stands at the place. */
    final void join(Mate mate, double x, double z) {
        then(() -> mate.ask("join"));
        until(2400, mate::arrived, () -> {
            throw new IllegalStateException(mate.name + " did not come in");
        });
        until(1200, () -> {
            stand(mate, x, z);
            boolean whole = laid();
            if (!whole) {
                floor();
            }
            return whole && mate.act("loaded 0 0 0").equals("true");
        }, () -> {
            throw new IllegalStateException(mate.name + "'s client never got the floor's chunk");
        });
        rest(5);
        then(() -> mate.act("close"));
    }

    final void stand(Mate mate, double x, double z) {
        new HostedGame(host, mate).stand(x, Y, z, 0.0F, 30.0F);
    }

    /**
     * Whether the floor is there. Laid while no guest is near it is not: a dedicated host reads a chunk nobody loaded as
     * empty and lets every write to it go (rule {@code chunks.residency}). With the spawn far off a guest came in over
     * nothing, fell 32 blocks and was dead for the whole play.
     */
    boolean laid() {
        for (int[] at : new int[][] {{0, 0}, {-8, -8}, {-8, 8}, {8, -8}, {8, 8}}) {
            if (world.block(at[0], Y - 1, at[1]) != 1) {
                return false;
            }
        }
        return true;
    }

    final void floor() {
        for (int x = -8; x <= 8; x++) {
            for (int z = -8; z <= 8; z++) {
                for (int y = Y - 1; y < Y + 12; y++) {
                    if (y < Y) {
                        world.setBlock(x, y, z, 1, 0);
                    } else {
                        air(x, y, z);
                    }
                }
            }
        }
    }

    /** Nothing at the place. Beta's RedPower lets nothing take the place of a gate: one goes once its block entity has. */
    final void air(int x, int y, int z) {
        world.setBlock(x, y, z, 0, 0);
        int left = host.world.getBlock(x, y, z);
        if (left != 0) {
            host.world.removeBlockEntity(x, y, z);
            net.minecraft.block.Block.BY_ID[left].neighborChanged(host.world, x, y, z, 0);
            world.setBlock(x, y, z, 0, 0);
        }
    }

    /** Every block the cases set, hold or give, by number and damage, each once: what a player of the pack can place. */
    static List<int[]> blocks() {
        if (System.getProperty("accept.machines").equals("all")) {
            return every();
        }
        java.util.Set<String> items = new java.util.LinkedHashSet<>(java.util.Arrays.asList(
                System.getProperty("accept.machines").split(",")));
        for (String item : System.getProperty("accept.items").split(",")) {
            items.add(item.replaceAll("[*].*", ""));
        }
        List<int[]> out = new ArrayList<>();
        for (String item : items) {
            String[] f = item.split(":");
            int id = f.length < 2 ? 0 : lazuria.tests.accept.guest.PackPlay.now(Integer.parseInt(f[0]));
            if (id > 0 && id < net.minecraft.block.Block.BY_ID.length && net.minecraft.block.Block.BY_ID[id] != null
                    && net.minecraft.item.Item.BY_ID[id] != null && !unheld(id, Integer.parseInt(f[1]))) {
                out.add(new int[] {id, Integer.parseInt(f[1]), 1});
            } else if (f.length > 1 && Integer.parseInt(f[0]) < 4096) {
                System.out.println("PLAY note " + item + " is no block to place here, asked as " + id);
            }
        }
        return out;
    }

    /** One of each kind of block a player can hold: a kind of its own is one its mod calls by a name of its own, and one without a name is none. */
    private static List<int[]> every() {
        List<int[]> out = new ArrayList<>();
        for (int id = 1; id < net.minecraft.block.Block.BY_ID.length; id++) {
            net.minecraft.item.Item item = net.minecraft.block.Block.BY_ID[id] == null ? null : net.minecraft.item.Item.BY_ID[id];
            java.util.Set<String> names = new java.util.HashSet<>();
            for (int meta = 0; item != null && meta < (item.hasCustomData() ? 16 : 1); meta++) {
                String name;
                try {
                    name = item.getTranslationKey(new net.minecraft.item.ItemStack(id, 1, meta));
                } catch (RuntimeException none) {
                    continue; // its mod has no such kind
                }
                if (name != null && names.add(name) && !unheld(id, meta)) {
                    out.add(new int[] {id, meta, 1});
                }
            }
        }
        return out;
    }

    /**
     * The rest of a machine that many of its blocks form (Railcraft's coke oven, blast furnace, water tank and rock
     * crusher), about the one at the start of the floor; true when the block is one of those.
     */
    final boolean structure(int id, int meta) {
        BlockEntity entity = host.world.getBlockEntity(0, Y, 0);
        String type = entity == null ? "" : entity.getClass().getSimpleName();
        int high = type.equals("TileCokeOven") || type.equals("TileWaterTank") ? 3 : type.equals("TileBlastFurnace") ? 4
                : type.equals("TileRockCrusher") ? 2 : 0;
        int deep = high == 2 ? 2 : 3;
        for (int x = -1; high > 0 && x <= 1; x++) {
            for (int y = 0; y < high; y++) {
                for (int z = 0; z < deep; z++) {
                    boolean core = deep == 3 && x == 0 && z == 1 && y > 0 && y < high - 1;
                    if (!core && (x != 0 || y != 0 || z != 0)) {
                        world.setBlock(x, Y + y, z, id, meta);
                    }
                }
            }
        }
        return high > 0;
    }

    /** A number and damage no player can hold, which stop the game as they are placed, in single player too. */
    static boolean unheld(int id, int meta) {
        net.minecraft.block.Block block = id < net.minecraft.block.Block.BY_ID.length
                ? net.minecraft.block.Block.BY_ID[id] : null;
        String type = block == null ? "" : block.getClass().getSimpleName();
        // the engines of BuildCraft and Forestry have three kinds and names for sixteen: no machine stands at the others
        return type.equals("LegacyBlock") || type.equals("BlockApparatusStone") && meta == 0
                || type.equals("BlockEngine") && meta > 2;
    }

    /** The number the pack gives what the original numbers {@code asked} ({@code PackPlay.now}). */
    static int own(int asked) {
        return lazuria.tests.accept.guest.PackPlay.now(asked);
    }

    /** The number and damage of the block whose stack has that name, or null: a number two mods ask tells neither. */
    static int[] named(String key) {
        for (int[] each : every()) {
            net.minecraft.item.ItemStack stack = new net.minecraft.item.ItemStack(each[0], 1, each[1]);
            if (key.equals(net.minecraft.item.Item.BY_ID[each[0]].getTranslationKey(stack))) {
                return each;
            }
        }
        return null;
    }

    /** Each achievement the guest gained on this host, and how often: a mod that asks first gives each once. */
    static String achievements(lazuria.multiplayer.game.guest.Guest guest) {
        StringBuilder out = new StringBuilder();
        for (Map.Entry<Integer, Integer> each : guest.stats.gained.all().entrySet()) {
            net.minecraft.stat.Stat stat = net.minecraft.stat.Stats.byKey(each.getKey());
            if (stat instanceof net.minecraft.stat.achievement.AchievementStat) {
                out.append(' ').append(stat.key).append('=').append(each.getValue());
            }
        }
        return out.toString();
    }

    static void ok(String what) {
        System.out.println("PLAY ok " + what);
    }

    static void fail(String what) {
        System.out.println("PLAY FAIL " + what);
    }

    /** Every item of the loaded world by {@code id:damage}: held, on a cursor, in a grid, in a block, on the ground. */
    final Map<String, Long> count() {
        return host.conservation.totals();
    }

    /** What changed between two counts, empty when nothing did. */
    static Map<String, Long> changed(Map<String, Long> before, Map<String, Long> after) {
        Map<String, Long> out = new TreeMap<>(after);
        before.forEach((item, n) -> out.merge(item, -n, Long::sum));
        out.values().removeIf(n -> n == 0);
        return out;
    }

    /**
     * Whether the guest's client shows the host's stacks in its open menu, its inventory and on its cursor. What Crafting
     * Table II offers is no stack: each client lists it itself.
     */
    static String seesOther(Mate mate) {
        String[] slots = mate.act("slots").split(" ");
        for (int i = 0; i < Math.min(slots.length, mate.player().menu.slots.size()); i++) {
            Object slot = mate.player().menu.slots.get(i);
            slots[i] = slot.getClass().getSimpleName().equals("SlotCraftingTableII")
                    ? HostedGame.text(HostedGame.triple(((InventorySlot) slot).getItem())) : slots[i];
        }
        String shown = String.join(" ", slots);
        StringBuilder menu = new StringBuilder();
        for (Object slot : mate.player().menu.slots) {
            menu.append(menu.length() == 0 ? "" : " ").append(HostedGame.text(HostedGame.triple(((InventorySlot) slot)
                    .getItem())));
        }
        StringBuilder inventory = new StringBuilder();
        for (ItemStack[] part : new ItemStack[][] {mate.player().inventory.items, mate.player().inventory.armor}) {
            for (ItemStack stack : part) {
                inventory.append(HostedGame.text(HostedGame.triple(stack))).append(' ');
            }
        }
        inventory.append(HostedGame.text(HostedGame.triple(mate.player().inventory.getCursorItem())));
        String held = mate.act("inventory");
        return !shown.equals(menu.toString()) ? "menu " + differ(menu.toString(), shown)
                : !held.equals(inventory.toString()) ? "inventory " + differ(inventory.toString(), held)
                : Tags.differ(mate.player(), Tags.of(mate.player()), mate.act("tags"));
    }

    private static String differ(String host, String guest) {
        String[] h = host.split(" ");
        String[] g = guest.split(" ");
        StringBuilder out = new StringBuilder(h.length == g.length ? "" : h.length + " slots, shown " + g.length);
        for (int i = 0; i < Math.min(h.length, g.length); i++) {
            out.append(h[i].equals(g[i]) ? "" : " " + i + ": " + h[i] + " shown as " + g[i]);
        }
        return out.toString();
    }
}
