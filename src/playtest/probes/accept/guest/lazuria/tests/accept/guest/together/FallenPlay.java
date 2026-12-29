package lazuria.tests.accept.guest.together;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import lazuria.multiplayer.game.guest.GuestPlayer;
import lazuria.multiplayer.game.server.Host;
import lazuria.multiplayer.game.server.Realms;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.inventory.slot.InventorySlot;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

/**
 * A guest dies again and again in Thaumcraft's armour with its things, the other far from it, and walks over what fell
 * once that is counted: as it stands, with a machine open and a stack on its cursor or in its grid, in the Nether with its
 * bed at home, and with Single Player Commands' keep-items on, where both die at once. Each thing is followed at every
 * tick, on the ground of every world and in every place of both players, so that one that goes says where it was last.
 */
final class FallenPlay extends Script {
    /** Slot, item, damage: the boots to the helmet, then what it carries. */
    private static final int[][] FIRST = {{36, own(2699), 6}, {37, own(2698), 5}, {38, own(2697), 4}, {39, own(2696), 3},
            {0, own(2707), 77}, {9, own(2680), 7}, {10, own(2665), 4}, {11, own(2656), 2}, {12, own(2668), 0},
            {13, own(2678), 9}};
    private static final int[][] SECOND = {{36, own(2717), 6}, {37, own(2716), 5}, {38, own(2715), 4}, {39, own(2714), 3},
            {0, own(2722), 77}, {9, own(2681), 7}, {10, own(2739), 0}, {11, own(2659), 2}, {12, own(2746), 0},
            {13, own(2679), 9}};
    private static final int CRYSTAL = own(2656);
    private static final int WAY = 700;
    private final Mate a;
    private final Mate b;
    private final Map<Integer, String> where = new TreeMap<>();
    private final Map<Integer, StringBuilder> way = new TreeMap<>();
    private boolean follows;
    private int ticks;
    private int[] place = {0, Y, 0};

    FallenPlay(Host host, List<Mate> mates) {
        super(host, mates);
        a = mates.get(0);
        b = mates.get(1);
        if (Boolean.getBoolean("accept.again")) {
            restarted();
            return;
        }
        then(this::floor);
        join(a, 0.5, 0.5);
        join(b, 7.4, 7.4);
        rest(70); // Beta lets nothing hurt a guest in its first 60 ticks
        for (int i = 1; i <= 3; i++) {
            plain("as it stands, " + i, () -> { });
        }
        for (int i = 1; i <= 2; i++) {
            plain("with an infuser open, " + i, () -> open(own(244), 1));
            plain("with a chest open, " + i, () -> open(54, 0));
            plain("with a stack in its grid, " + i, this::grid);
        }
        for (int i = 1; i <= 2; i++) {
            nether("in the Nether, " + i);
        }
        then(() -> {
            if (helper(a) == null) {
                System.out.println("PLAY note no Single Player Commands here");
                return;
            }
            for (int i = 1; i <= 3; i++) {
                kept("keeping its things, " + i, () -> { });
            }
            kept("keeping its things and leaving dead", this::comesBack);
            kept("keeping its things, and turning that off while dead", () -> switched(a));
            stopsDead();
        });
    }

    @Override
    void everyTick() {
        ticks++;
        if (!follows) {
            return;
        }
        Map<Integer, String> now = new TreeMap<>();
        for (Realms.Realm realm : host.realms.all()) {
            for (Object o : realm.world.entities) {
                if (o instanceof ItemEntity && ((ItemEntity) o).item != null && !((Entity) o).removed) {
                    Entity at = (Entity) o;
                    put(now, ((ItemEntity) o).item, "ground " + (int) Math.floor(at.x) + "," + (int) Math.floor(at.y) + ","
                            + (int) Math.floor(at.z) + (realm.world.dimension.id == 0 ? "" : " in " + realm.world.dimension.id));
                }
            }
        }
        for (Mate mate : mates) {
            if (mate.gone()) {
                continue;
            }
            GuestPlayer p = mate.player();
            List<Object> seen = new ArrayList<>();
            List<List<?>> menus = new ArrayList<>();
            menus.add(p.playerMenu.slots);
            if (p.menu != p.playerMenu) {
                menus.add(p.menu.slots);
            }
            for (List<?> slots : menus) {
                for (int i = 0; i < slots.size(); i++) {
                    ItemStack stack = ((InventorySlot) slots.get(i)).getItem();
                    if (stack != null && seen.stream().noneMatch(each -> each == stack)) { // a pack's slot is in both menus
                        seen.add(stack);
                        put(now, stack, mate.name + " slot " + i);
                    }
                }
            }
            put(now, p.inventory.getCursorItem(), mate.name + " cursor");
        }
        for (Integer thing : way.keySet()) {
            String is = now.getOrDefault(thing, "nowhere");
            if (!is.equals(where.put(thing, is))) {
                way.get(thing).append(" | ").append(ticks).append(' ').append(is);
            }
        }
    }

    private static void put(Map<Integer, String> now, ItemStack stack, String at) {
        if (stack != null) {
            now.merge(stack.id, at + (stack.size == 1 ? "" : " times " + stack.size), (one, two) -> one + " and " + two);
        }
    }

    /** The floor with a wall about it: what falls rolls up to six blocks, and over the edge it was gone. */
    private void pen(World world, int x0, int y0, int z0) {
        for (int x = -9; x <= 9; x++) {
            for (int z = -9; z <= 9; z++) {
                for (int y = -1; y < 5; y++) {
                    boolean wall = Math.abs(x) > 7 || Math.abs(z) > 7;
                    int is = y < 0 ? 1 : wall && y < 3 ? 20 : 0;
                    if (world.getBlock(x0 + x, y0 + y, z0 + z) != is) {
                        world.setBlock(x0 + x, y0 + y, z0 + z, is);
                    }
                }
            }
        }
    }

    private void begin(boolean both) {
        then(() -> {
            follows = false;
            for (Realms.Realm realm : host.realms.all()) {
                for (Object o : realm.world.entities.toArray()) {
                    if (o instanceof ItemEntity) {
                        ((Entity) o).remove();
                    }
                }
            }
            for (Mate mate : mates) {
                mate.act("close");
                java.util.Arrays.fill(mate.player().inventory.items, null);
                java.util.Arrays.fill(mate.player().inventory.armor, null);
                mate.player().health = 20;
            }
            place = new int[] {0, Y, 0};
            pen(host.world, 0, Y, 0);
            stand(a, 0.5, 0.5);
            stand(b, 7.4, 7.4);
        });
        rest(20);
        then(() -> {
            way.clear();
            where.clear();
            carries(a, FIRST);
            if (both) {
                carries(b, SECOND);
            }
            follows = true;
        });
        rest(20);
    }

    private void carries(Mate mate, int[][] things) {
        for (int[] thing : things) {
            ItemStack[] of = thing[0] < 36 ? mate.player().inventory.items : mate.player().inventory.armor;
            of[thing[0] % 36] = new ItemStack(thing[1], 1, thing[2]);
            way.put(thing[1], new StringBuilder());
        }
    }

    private static void kill(Mate mate) {
        mate.player().health = 1;
        mate.player().takeDamage(null, 6); // a greater blow wears the armour out, in Beta
    }

    private void plain(String how, Runnable first) {
        begin(false);
        then(first::run);
        rest(5);
        then(() -> {
            System.out.println("PLAY note " + how + ", as it dies: the crystal is at " + where.get(CRYSTAL));
            kill(a);
        });
        rest(60);
        then(() -> {
            System.out.println("PLAY note " + how + ", dead: the crystal is at " + where.get(CRYSTAL));
            a.act("respawn");
        });
        rest(20);
        sweep();
        then(() -> count(how + ": ", a, FIRST));
    }

    /** Opens the block there and takes the crystal on the cursor. */
    private void open(int id, int meta) {
        world.setBlock(2, Y, 0, id, meta);
        a.act("hold -");
        a.player().inventory.items[0] = null;
        a.act("use 2 " + Y + " 0 1");
        rest(5);
        then(() -> {
            if (a.player().menu == a.player().playerMenu) {
                fail("the block " + id + " does not open");
            }
            take();
        });
        then(() -> { // what was in the hand as the block was used is among the ten too
            ItemStack[] items = a.player().inventory.items;
            items[1] = new ItemStack(FIRST[4][1], 1, FIRST[4][2]);
        });
    }

    /** The crystal lies in the grid of its own pack, and the pick on the cursor. */
    private void grid() {
        a.act("own");
        rest(3);
        then(this::take);
        then(() -> a.act("click 1 0 false"));
        rest(3);
    }

    private void take() {
        List<?> slots = a.player().menu.slots;
        for (int i = 0; i < slots.size(); i++) {
            ItemStack stack = ((InventorySlot) slots.get(i)).getItem();
            if (stack != null && stack.id == CRYSTAL) {
                a.act("click " + i + " 0 false");
                break;
            }
        }
        rest(3);
    }

    private void through() {
        then(() -> {
            GuestPlayer p = a.player();
            int from = p.dimension;
            // as a portal does it: its search for a place reads chunks nobody has loaded, and never ends in empty ones
            lazuria.multiplayer.game.world.ChunkResidency.loadingWhile(() -> host.as(p, () -> host.mc.changeDimension()));
            if (a.player().dimension == from) {
                fail("the guest stays in dimension " + from);
            }
        });
        rest(60);
    }

    private void nether(String how) {
        begin(false);
        through();
        then(() -> {
            place = new int[] {(int) Math.floor(a.player().x), 90, (int) Math.floor(a.player().z)};
            pen(a.player().world, place[0], place[1], place[2]);
            new HostedGame(host, a).stand(place[0] + 0.5, place[1], place[2] + 0.5, 0.0F, 30.0F);
        });
        rest(40);
        then(() -> kill(a));
        rest(60);
        then(() -> {
            told(how + ", dead: ", there("ground", FIRST));
            a.act("respawn");
        });
        rest(60);
        then(() -> {
            if (a.player().dimension == 0) {
                ok(how + ": it comes back to life at home");
            } else {
                fail(how + ": it comes back to life in " + a.player().dimension);
            }
        });
        through();
        sweep();
        then(() -> count(how + ": ", a, FIRST));
        through();
        then(() -> count(how + ", home again: ", a, FIRST));
    }

    private void kept(String how, Runnable whileDead) {
        begin(true);
        die(how);
        then(() -> b.act("respawn"));
        rest(20);
        then(whileDead::run);
        then(() -> a.act("respawn"));
        rest(40);
        then(() -> {
            count(how + ", the first: ", a, FIRST);
            count(how + ", the second: ", b, SECOND);
            filed(how + ", alive: ", false);
        });
    }

    private void die(String how) {
        then(() -> {
            for (Mate mate : mates) {
                GuestPlayer p = mate.player();
                host.as(p, () -> keep(mate));
            }
        });
        rest(5);
        then(() -> {
            kill(a);
            kill(b);
            filed(how + ", dead: ", true); // at once: a host that is killed now has no more than this
        });
        rest(60);
    }

    private void comesBack() {
        then(a::leave);
        rest(40);
        then(() -> a.ask("join"));
        until(2400, a::arrived, () -> fail(a.name + " did not come back"));
        rest(40);
    }

    private void switched(Mate mate) {
        host.as(mate.player(), () -> turn(mate));
    }

    /** The host stops with the first dead, its things kept; {@link #restarted} goes on. */
    private void stopsDead() {
        begin(true);
        die("before the host stops");
        then(() -> b.act("respawn"));
        rest(40);
        then(() -> count("before the host stops, the second: ", b, SECOND));
    }

    private void restarted() {
        then(() -> a.ask("join"));
        until(2400, a::arrived, () -> fail(a.name + " did not come back"));
        join(b, 7.4, 7.4);
        rest(40);
        then(() -> {
            if (helper(a) == null) {
                return;
            }
            for (int[][] things : new int[][][] {FIRST, SECOND}) {
                for (int[] thing : things) {
                    way.put(thing[1], new StringBuilder());
                }
            }
            follows = true;
            rest(5);
            then(() -> a.act("respawn"));
            rest(40);
            then(() -> {
                count("the host stopped and started, the first: ", a, FIRST);
                count("the host stopped and started, the second: ", b, SECOND);
            });
            comesBack();
            then(() -> count("and once it left alive and came back: ", a, FIRST));
        });
    }

    /** What the first guest's file has: its things as kept while it is dead, and in its pack alone once it lives. */
    private void filed(String when, boolean dead) {
        try (java.io.InputStream in = java.nio.file.Files.newInputStream(((net.minecraft.world.storage.AlphaWorldStorage)
                host.world.storage).getDirectory().toPath().resolve("players").resolve(a.name + ".dat"))) {
            net.minecraft.nbt.NbtCompound file = net.minecraft.nbt.NbtIo.readCompressed(in);
            int kept = file.contains("lazuria:kept") ? file.getCompound("lazuria:kept").getList("Inventory").size() : 0;
            int pack = file.getList("Inventory").size();
            String is = when + "its file has " + pack + " in its pack and " + kept + " kept";
            if (pack == (dead ? 0 : 10) && kept == (dead ? 10 : 0)) {
                ok(is);
            } else {
                fail(is);
            }
        } catch (java.io.IOException error) {
            fail(when + "its file: " + error);
        }
    }

    /** What Single Player Commands keeps for the player, or null without that mod. */
    private static Object helper(Mate mate) {
        try {
            for (Class<?> at = mate.player().getClass(); at != null; at = at.getSuperclass()) {
                for (java.lang.reflect.Field field : at.getDeclaredFields()) {
                    if (field.getType().getSimpleName().equals("PlayerHelper")) {
                        field.setAccessible(true);
                        return field.get(mate.player());
                    }
                }
            }
            return null;
        } catch (IllegalAccessException error) {
            throw new IllegalStateException(error);
        }
    }

    /** The player's own {@code /keepitems}, which turns it about: once, so that it is on. */
    private static void keep(Mate mate) {
        try {
            Object helper = helper(mate);
            java.lang.reflect.Field keeps = helper.getClass().getField("keepitems");
            if (!keeps.getBoolean(helper)) {
                turn(mate);
            }
            System.out.println("PLAY note " + mate.name + " keeps its things: " + keeps.getBoolean(helper));
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
    }

    private static void turn(Mate mate) {
        try {
            Object helper = helper(mate);
            helper.getClass().getMethod("processCommand", String.class).invoke(helper, "/keepitems");
            System.out.println("PLAY note " + mate.name + " keeps its things now: " + helper.getClass().getField("keepitems").getBoolean(helper));
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
    }

    private void sweep() {
        for (int x = -7; x <= 7; x++) {
            for (int z = -7; z <= 7; z += 2) {
                int[] at = {x, z};
                then(() -> new HostedGame(host, a).stand(place[0] + at[0] + 0.5, place[1], place[2] + at[1] + 0.5, 0.0F, 30.0F));
                rest(4);
            }
        }
        rest(20);
    }

    /** The things not at that place, each with its way. */
    private List<String> there(String place, int[][] things) {
        List<String> not = new ArrayList<>();
        for (int[] thing : things) {
            String is = where.get(thing[1]);
            if (!is.startsWith(place) || is.contains(" and ") || is.contains(" times ")) {
                String all = way.get(thing[1]).toString();
                not.add(thing[1] + all.substring(Math.max(0, all.length() - WAY)));
            }
        }
        return not;
    }

    private void count(String when, Mate mate, int[][] things) {
        List<String> not = there(mate.name + " slot", things);
        String other = seesOther(mate);
        told(when, not);
        if (other != null) {
            fail(when + "its client shows other: " + other);
        }
    }

    private static void told(String when, List<String> not) {
        if (not.isEmpty()) {
            ok(when + "all ten are there, each once");
        } else {
            fail(when + (10 - not.size()) + " of ten are there; the others: " + not);
        }
    }
}
