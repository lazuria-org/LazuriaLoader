package lazuria.tests.accept.guest.together;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import lazuria.multiplayer.game.server.Host;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;

/**
 * One of Thaumcraft's monoliths, as two guests come upon it: they walk through land nobody saw until one stands there, lay
 * its four crystals, go into the room below, open the next one with a keystone, and both see the same all along. Then
 * two days and nights go by with monsters about: no creature that only the newer game has may be among them.
 */
final class MonolithPlay extends Script {
    private static final String MOD = "mod_ThaumCraft";
    private static final int HIDDEN = own(240);
    /** Thaumcraft's blocks, ten in a row by its own numbers. */
    private static final java.util.Set<Integer> THAUMCRAFTS = java.util.stream.IntStream.range(240, 250).map(Script::own)
            .boxed().collect(java.util.stream.Collectors.toSet());
    private static final int STEP = 64;
    private static final int[][] SIDES = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
    private final Mate a;
    private final Mate b;
    private final Map<String, Integer> met = new TreeMap<>();
    private int[] core;
    private int[] lock;
    private int walked;

    MonolithPlay(Host host, List<Mate> mates) {
        super(host, mates);
        a = mates.get(0);
        b = mates.get(1);
        then(this::floor);
        join(a, 0.5, -1.5);
        join(b, 2.5, -1.5);
        rest(70);
        walk();
        crystals();
        keystone();
        days();
    }

    @Override
    void everyTick() {
        if (walked > 0) {
            for (Object o : host.world.entities) {
                if (o instanceof MobEntity && !(o instanceof PlayerEntity)) {
                    met.merge(o.getClass().getName(), 1, Math::max);
                }
            }
        }
    }

    private void walk() {
        int[] at = {0, 0, 1, 0}; // x, z, the leg's length and how far along it
        int[] way = {1, 0, 0};
        until(400 * 12, () -> {
            if (walked++ % 12 != 0) { // the land about one stop is made before the next
                hold(at);
                return false;
            }
            core = found();
            if (core != null) {
                return true;
            }
            at[0] += way[0] * STEP;
            at[1] += way[1] * STEP;
            if (++at[3] == at[2]) {
                at[3] = 0;
                int turn = way[0];
                way[0] = -way[1];
                way[1] = turn;
                at[2] += ++way[2] % 2 == 0 ? 1 : 0;
            }
            hold(at);
            return false;
        }, () -> fail("no monolith within " + walked + " ticks of walking, at " + at[0] + "," + at[1]));
        until(600, () -> {
            for (Mate mate : mates) {
                beside(mate);
            }
            return a.act("loaded " + core[0] + " " + core[1] + " " + core[2]).equals("true")
                    && b.act("loaded " + core[0] + " " + core[1] + " " + core[2]).equals("true");
        }, () -> fail("the monolith's land never came to both"));
        rest(100);
        then(() -> {
            int high = 0;
            for (int y = core[1] + 1; y < core[1] + 12; y++) {
                high += world.block(core[0], y, core[2]) == HIDDEN ? 1 : 0;
            }
            same("a monolith " + high + " blocks high at " + core[0] + "," + core[1] + "," + core[2] + ", found after " + walked
                    + " ticks", 4, 9);
        });
    }

    private void hold(int[] at) {
        for (Mate mate : mates) {
            new HostedGame(host, mate).stand(at[0] + 0.5, 110, at[1] + 0.5, 0.0F, 30.0F);
        }
    }

    /** On the ring of stone about the monolith's foot, the earth over it taken away. */
    private void beside(Mate mate) {
        for (int x = -2; x <= 2; x++) {
            for (int z = -2; z <= 2; z++) {
                for (int y = 1; y <= 4; y++) {
                    if ((x != 0 || z != 0) && world.block(core[0] + x, core[1] + y, core[2] + z) != 0) {
                        world.setBlock(core[0] + x, core[1] + y, core[2] + z, 0, 0);
                    }
                }
            }
        }
        double side = mate == a ? 1.5 : -0.5;
        new HostedGame(host, mate).stand(core[0] + side, core[1] + 1, core[2] + side, 0.0F, 30.0F);
    }

    /** The heart of the first monolith the mod lists in this world, or null. */
    private int[] found() {
        try {
            java.lang.reflect.Field all = Kept.type(MOD).getDeclaredField("SpecialTileHM");
            for (Object place : ((Map<?, ?>) all.get(null)).values()) {
                Class<?> type = place.getClass();
                if (type.getField("type").getByte(place) == 2 && type.getField("dimension").getByte(place) == 0) {
                    int x = type.getField("x").getInt(place);
                    int z = type.getField("z").getInt(place);
                    int listed = type.getField("y").getInt(place);
                    for (int y = listed - 8; y < listed + 8; y++) {
                        if (host.world.getBlock(x, y, z) == HIDDEN && host.world.getBlockMetadata(x, y, z) == 5) {
                            return new int[] {x, y, z};
                        }
                    }
                }
            }
            return null;
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
    }

    /** The guests lay the crystal each of the four stones asks for, turn about; the heart opens the way down. */
    private void crystals() {
        for (int side = 0; side < 4; side++) {
            int[] by = SIDES[side];
            int of = side;
            Mate mate = side % 2 == 0 ? a : b;
            then(() -> {
                beside(a);
                beside(b);
                int crystal = asked()[of];
                mate.act("hold " + own(2656) + ":" + crystal + "*1");
                mate.player().inventory.items[mate.player().inventory.selectedSlot] = new ItemStack(own(2656), 1, crystal);
            });
            rest(3);
            then(() -> mate.act("use " + (core[0] + by[0]) + " " + core[1] + " " + (core[2] + by[1]) + " 1"));
            rest(5);
        }
        rest(60);
        then(() -> {
            told(world.block(core[0], core[1], core[2]) == 0, "with its four crystals laid the monolith opens: its heart is "
                    + world.block(core[0], core[1], core[2]) + ", health " + a.player().health + " and " + b.player().health);
            told(found() == null, "and it is off the mod's list");
        });
        until(200, () -> {
            for (Mate mate : mates) {
                stands(mate, core[0], core[2]);
            }
            return false;
        }, () -> { });
        then(() -> {
            room("the room below");
            same("the room below", core[1] - 3, 9);
        });
    }

    /** On the floor of the room nearest to there: the shaft goes down to where the rooms are, whatever the land's height. */
    private void stands(Mate mate, int x, int z) {
        for (int far = 0; far < 6; far++) {
            for (int[] way : SIDES) {
                for (int y = 3; y < 16; y++) {
                    int px = x + way[0] * far;
                    int pz = z + way[1] * far;
                    if (world.block(px, y - 1, pz) != 0 && world.block(px, y, pz) == 0 && world.block(px, y + 1, pz) == 0) {
                        new HostedGame(host, mate).stand(px + 0.5, y, pz + 0.5, 0.0F, 30.0F);
                        return;
                    }
                }
            }
        }
        new HostedGame(host, mate).stand(x + 0.5, 40, z + 0.5, 0.0F, 30.0F);
    }

    private int[] asked() {
        try {
            net.minecraft.block.entity.BlockEntity heart = host.world.getBlockEntity(core[0], core[1], core[2]);
            byte[] runes = (byte[]) heart.getClass().getField("runes").get(heart);
            return new int[] {runes[0], runes[1], runes[2], runes[3]};
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
    }

    /** What is in the rooms under the monolith: its chests and what they hold, and a door that is shut. */
    private void room(String what) {
        Map<String, Integer> blocks = new TreeMap<>();
        StringBuilder chests = new StringBuilder();
        for (int x = -24; x <= 24; x++) {
            for (int z = -24; z <= 24; z++) {
                for (int y = 1; y < core[1] - 8; y++) {
                    int id = host.world.getBlock(core[0] + x, y, core[2] + z);
                    int meta = host.world.getBlockMetadata(core[0] + x, y, core[2] + z);
                    if (id == HIDDEN && meta == 4) {
                        lock = new int[] {core[0] + x, y, core[2] + z};
                    }
                    if (THAUMCRAFTS.contains(id)) {
                        blocks.merge(id + ":" + meta, 1, Integer::sum);
                    }
                    if (id == own(242) && meta == 8) {
                        Inventory chest = (Inventory) host.world.getBlockEntity(core[0] + x, y, core[2] + z);
                        int full = 0;
                        for (int slot = 0; slot < chest.getSize(); slot++) {
                            full += chest.getItem(slot) == null ? 0 : 1;
                        }
                        chests.append(' ').append(full);
                    }
                }
            }
        }
        System.out.println("PLAY note " + what + " has " + blocks + ", stacks in its chests:" + chests + ", its lock at "
                + java.util.Arrays.toString(lock));
    }

    /** One opens the lock with a keystone; the next room is there for both. */
    private void keystone() {
        then(() -> {
            if (lock == null) {
                fail("the room has no lock");
                return;
            }
            for (Mate mate : mates) {
                stands(mate, lock[0] + (int) Math.signum(core[0] - lock[0]) * 2, lock[2] + (int) Math.signum(core[2] - lock[2]) * 2);
            }
            b.act("hold " + own(2737) + ":1*1");
            b.player().inventory.items[b.player().inventory.selectedSlot] = new ItemStack(own(2737), 1, 1);
        });
        rest(5);
        then(() -> {
            if (lock != null) {
                int side = core[0] < lock[0] ? 4 : core[0] > lock[0] ? 5 : core[2] < lock[2] ? 2 : 3;
                b.act("use " + lock[0] + " " + lock[1] + " " + lock[2] + " " + side);
            }
        });
        rest(60);
        then(() -> {
            if (lock != null) {
                told(world.block(lock[0], lock[1], lock[2]) != HIDDEN, "a keystone opens the lock: " + world.block(lock[0], lock[1],
                        lock[2]) + ", the stack left " + b.player().inventory.items[b.player().inventory.selectedSlot]);
                room("with the next room open it");
                same("both rooms", core[1] - 3, 22);
            }
        });
    }

    /** Whether both guests have the host's blocks about the monolith, so far down and so far to each side. */
    private void same(String what, int down, int wide) {
        int wrong = 0;
        String first = "";
        for (int y = core[1] - down; y < core[1] + 9; y++) {
            StringBuilder own = new StringBuilder();
            for (int x = core[0] - wide; x <= core[0] + wide; x++) {
                for (int z = core[2] - wide; z <= core[2] + wide; z++) {
                    own.append(host.world.getBlock(x, y, z)).append(':').append(host.world.getBlockMetadata(x, y, z)).append(' ');
                }
            }
            for (Mate mate : mates) {
                String[] shown = mate.act("layer " + y + " " + (core[0] - wide) + " " + (core[2] - wide) + " " + (core[0] + wide) + " "
                        + (core[2] + wide)).split(" ");
                String[] is = own.toString().split(" ");
                for (int i = 0; i < is.length; i++) {
                    if (!is[i].equals(shown[i]) && !is[i].startsWith("18:")) { // a leaf notes its decay, and tells nobody
                        wrong++;
                        first = first.isEmpty() ? mate.name + " at " + (i / (2 * wide + 1) - wide) + "," + (y - core[1]) + ","
                                + (i % (2 * wide + 1) - wide) + " has " + shown[i] + " for " + is[i] : first;
                    }
                }
            }
        }
        told(wrong == 0, what + ": both guests see the host's own blocks" + (wrong == 0 ? "" : ", but " + wrong + ": " + first));
    }

    /** Two days and nights with monsters about. */
    private void days() {
        then(() -> {
            monsters(true);
            new HostedGame(host, a).stand(core[0] + 1.5, core[1] + 1, core[2] + 1.5, 0.0F, 30.0F);
        });
        for (int i = 0; i < 48000 / 20; i++) {
            rest(20);
            then(() -> {
                for (Mate mate : mates) {
                    mate.player().health = 20;
                }
            });
        }
        then(() -> {
            monsters(false);
            String newer = "";
            for (String type : met.keySet()) {
                newer += type.contains("bridge125") || type.startsWith("C_") ? " " + type : ""; // what the bridge translates of it
            }
            told(!met.isEmpty() && newer.isEmpty(), "in two days " + met.keySet() + " came, of the newer game's own:" + newer);
        });
    }

    private void monsters(boolean may) {
        try {
            java.lang.reflect.Field on = host.settings.getClass().getDeclaredField("spawnMonsters");
            on.setAccessible(true);
            on.setBoolean(host.settings, may);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
    }

    private static void told(boolean good, String what) {
        if (good) {
            ok(what);
        } else {
            fail(what);
        }
    }
}
