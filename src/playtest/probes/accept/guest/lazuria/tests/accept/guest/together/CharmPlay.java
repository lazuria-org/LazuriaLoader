package lazuria.tests.accept.guest.together;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import lazuria.multiplayer.game.server.Host;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.item.ItemStack;

/**
 * What a player carries and wears of Thaumcraft, in the hands of two guests at once: the charms of vigor and against the
 * undead, the mask of cruelty, the void bracelet and its compass, the crystal ball, the bone bow, the dawnstone; and a guest that dies with
 * such things on it and picks them up again. The charms work once in a second of the clock, so their scenes run at the
 * game's own pace.
 */
final class CharmPlay extends Script {
    private static final String MOD = "mod_ThaumCraft";
    private static final float FAST = Float.parseFloat(System.getProperty("scenario.speed", "1"));
    private final Mate a;
    private final Mate b;

    CharmPlay(Host host, List<Mate> mates) {
        super(host, mates);
        a = mates.get(0);
        b = mates.get(1);
        then(this::floor);
        join(a, 0.5, -3.5);
        join(b, 3.5, -3.5);
        rest(70); // Beta lets nothing hurt a guest in its first 60 ticks
        if (Boolean.getBoolean("accept.again")) {
            ball(b, "after the host's restart one that never used it");
            return;
        }
        mask();
        vigor();
        undead();
        network();
        compass();
        bow();
        dawn();
        death();
    }

    /** When the zombie struck the first guest and when its charm wore, by ticks and by the clock the charm goes by. */
    private final StringBuilder struck = new StringBuilder();
    private String state = "";
    private int ticks;
    private long since;

    @Override
    void everyTick() {
        ticks++;
        if (since == 0 || a.gone()) {
            return;
        }
        String now = "health " + a.player().health + " worn " + worn(a, 9);
        if (!now.equals(state)) {
            state = now;
            struck.append(" | tick ").append(ticks).append(", ").append(System.currentTimeMillis() - since).append(" ms: ").append(now);
        }
    }

    private void clear() {
        then(() -> {
            world.speed(FAST);
            for (Mate mate : mates) {
                if (mate.player().health <= 0) {
                    fail(mate.name + " died of the scene before");
                    mate.act("respawn");
                }
                Arrays.fill(mate.player().inventory.items, null);
                Arrays.fill(mate.player().inventory.armor, null);
                mate.act("key -99 false");
                mate.act("close");
                mate.player().health = 20;
            }
            for (Object o : host.world.entities.toArray()) {
                if (o instanceof ItemEntity || o instanceof MobEntity && o != a.player() && o != b.player()) {
                    ((Entity) o).remove();
                }
            }
            floor();
            stand(a, 0.5, -3.5);
            stand(b, 3.5, -3.5);
        });
        rest(20);
    }

    /** One looks at the other through the mask of cruelty: who is slowed by it stays where it is until that is over. */
    private void mask() {
        clear();
        then(() -> {
            stand(a, 0.5, -6.5);
            stand(b, 0.5, -2.5);
            give(a, 39, own(2740), 0, 1);
            world.speed(1);
        });
        rest(5);
        then(() -> a.act("aim 0.5 " + (Y + 1.2) + " -2.5"));
        until(1200, () -> slowed(b), () -> fail("the mask slowed nobody in a minute"));
        then(() -> Arrays.fill(a.player().inventory.armor, null));
        double[] went = new double[2];
        for (int i = 0; i < 2; i++) {
            int walk = i;
            rest(i == 0 ? 10 : 110);
            then(() -> {
                went[walk] = b.player().z;
                b.act("key 17 true");
            });
            rest(20);
            then(() -> {
                went[walk] = b.player().z - went[walk];
                b.act("key 17 false");
            });
        }
        then(() -> told(Math.abs(went[0]) < 0.6 && went[1] > 3, "a guest slowed by the other's mask of cruelty goes " + went[0]
                + " blocks in a second, and once it is over " + went[1]));
    }

    private static boolean slowed(Mate mate) {
        net.minecraft.nbt.NbtCompound save = new net.minecraft.nbt.NbtCompound();
        mate.player().writeNbtWithoutId(save);
        net.minecraft.nbt.NbtList effects = save.getList("ActiveEffects");
        for (int i = 0; i < effects.size(); i++) {
            if (((net.minecraft.nbt.NbtCompound) effects.get(i)).getByte("Id") == 2) {
                return true;
            }
        }
        return false;
    }

    /** Both stand under water for a minute: each one's own charm gives its breath back. */
    private void vigor() {
        clear();
        then(() -> {
            for (int x : new int[] {-3, 3}) {
                for (int y = Y; y < Y + 3; y++) {
                    for (int[] side : new int[][] {{-1, 0}, {1, 0}, {0, -1}, {0, 1}}) {
                        world.setBlock(x + side[0], y, side[1], 20, 0);
                    }
                    world.setBlock(x, y, 0, 9, 0);
                }
            }
            give(a, 9, own(2679), 0, 1);
            give(b, 9, own(2679), 0, 1);
            stand(a, -2.5, 0.5);
            stand(b, 3.5, 0.5);
            world.speed(1);
        });
        rest(1200);
        then(() -> {
            int[] worn = {worn(a, 9), worn(b, 9)};
            told(a.player().health == 20 && b.player().health == 20 && worn[0] >= 5 && Math.abs(worn[0] - worn[1]) <= 1,
                    "a minute under water, each with a charm of vigor: health " + a.player().health + " and " + b.player().health
                            + ", charms worn " + worn[0] + " and " + worn[1]);
        });
    }

    /** A zombie comes for each; the charm turns it away from its own player. */
    private void undead() {
        clear();
        then(() -> {
            monsters(true);
            host.world.setTime(18000);
            give(a, 9, own(2680), 0, 1);
            give(b, 9, own(2680), 0, 1);
            for (int at : new int[] {-5, 5}) { // a pen for each, that no blow throws it off the floor
                for (int along = -3; along <= 3; along++) {
                    for (int y = Y; y < Y + 3; y++) {
                        world.setBlock(at - 3, y, along, 20, 0);
                        world.setBlock(at + 3, y, along, 20, 0);
                        world.setBlock(at + along, y, -3, 20, 0);
                        world.setBlock(at + along, y, 3, 20, 0);
                    }
                }
            }
            stand(a, -5.5, -0.5);
            stand(b, 4.5, -0.5);
            world.speed(1);
        });
        rest(5);
        then(() -> {
            world.spawn("Zombie", -3.5, Y, 1.5);
            world.spawn("Zombie", 6.5, Y, 1.5);
            ticks = 0;
            since = System.currentTimeMillis();
        });
        rest(600);
        then(() -> {
            int[] worn = {worn(a, 9), worn(b, 9)};
            told(worn[0] > 0 && worn[1] > 0, "each guest's charm against the undead works on the zombie after it: worn " + worn[0]
                    + " and " + worn[1] + ", health " + a.player().health + " and " + b.player().health);
            System.out.println("PLAY note since the zombie came:" + struck);
            since = 0;
            monsters(false);
            host.world.setTime(1000);
        });
    }

    /** One links its bracelet to a seal's network and is taken there from afar, where the other sees it arrive. */
    private void network() {
        clear();
        then(() -> world.setBlock(0, Y, 1, 1, 0));
        for (String item : new String[] {own(2658) + ":0", own(2659) + ":0", own(2659) + ":1", own(2659) + ":2"}) {
            holds(a, item);
            then(() -> a.act("use 0 " + Y + (item.equals(own(2658) + ":0") ? " 1 2" : " 0 1")));
            rest(2);
        }
        rest(20);
        holds(a, own(2665) + ":0");
        then(() -> a.act("use 0 " + Y + " 0 1"));
        rest(5);
        then(() -> {
            told(worn(a, a.player().inventory.selectedSlot) == 3, "the bracelet is linked to the seal's network: "
                    + worn(a, a.player().inventory.selectedSlot) + ", told " + a.act("chat"));
            told(a.act("chat").split("linked the bracelet", -1).length == 2, "and it reads so once: " + a.act("chat"));
            stand(a, -6.5, 7.5);
        });
        rest(20);
        then(() -> a.act("useitem"));
        rest(20);
        then(() -> {
            String seen = b.act("entities");
            int x = (int) Math.floor(a.player().x);
            int z = (int) Math.floor(a.player().z);
            told(x == 0 && Math.abs(z) <= 1 && seen.contains("player:" + a.name + "@" + x + "," + z) && a.act("where").startsWith("0."),
                    "it takes its guest to the seal: the host has it at " + x + "," + z + ", itself " + a.act("where")
                            + ", the other sees " + seen);
            told(!b.act("chat").contains("destinations") && !b.act("chat").contains("linked"), "the other is told nothing of it: "
                    + b.act("chat"));
            stand(a, 0.5, -3.5);
        });
        rest(10);
        holds(a, own(2668) + ":0");
        then(() -> a.act("use 0 " + Y + " 0 1"));
        rest(10);
        then(() -> {
            told(a.act("screen").endsWith("GuiCrystalBall") && knows(a), "the crystal ball reads the seal: " + a.act("screen")
                    + ", it knows the runes " + knows(a) + ", told " + a.act("chat"));
            told(b.act("screen").isEmpty(), "and opens nothing for the other: " + b.act("screen"));
            a.act("close");
        });
        ball(a, "the one that read it");
        ball(b, "the other");
        then(b::leave);
        rest(20);
        join(b, 3.5, -3.5);
        ball(b, "the other once it left and came back");
    }

    /** A crystal ball used in the air shows what the runes the world's players have read mean. */
    private void ball(Mate mate, String who) {
        holds(mate, own(2668) + ":0");
        then(() -> mate.act("useitem"));
        rest(10);
        then(() -> {
            told(mate.act("screen").endsWith("GuiCrystalBall") && knows(mate), "the crystal ball in the hand of " + who + ": "
                    + mate.act("screen") + ", it knows the runes read before: " + knows(mate));
            mate.act("close");
        });
        rest(5);
    }

    /** Whether the open ball's own list of runes begins with 0, 1, 2, the only ones read here. */
    private static boolean knows(Mate mate) {
        String list = "";
        try {
            for (int i = 1; i <= 3; i++) {
                list += mate.act("kept screen sealData rune" + i + " 0") + " ";
            }
        } catch (IllegalStateException none) {
            return false;
        }
        return list.equals("0 1 2 ");
    }

    /** A monolith's mark on the mod's list turns the needle of whoever carries the compass, and only while it does. */
    private void compass() {
        clear();
        then(() -> {
            world.setBlock(6, Y, 0, own(240), 2);
            try {
                Class<?> type = Kept.type("thaumcraft.SISpecialTile");
                Object mark = null;
                for (java.lang.reflect.Constructor<?> maker : type.getConstructors()) {
                    if (maker.getParameterCount() == 6) {
                        mark = maker.newInstance(6, Y, 0, (byte) 0, (byte) 0, (byte) 2);
                    }
                }
                Kept.type(MOD).getMethod("AddSpecialTileToList", type).invoke(null, mark);
            } catch (ReflectiveOperationException error) {
                throw new IllegalStateException(error);
            }
            give(a, 9, own(2739), 0, 1);
        });
        rest(500);
        then(() -> {
            String carries = a.act("kept " + MOD + " inventory 3");
            String without = b.act("kept " + MOD + " inventory 3");
            String at = a.act("texture TextureVoidCompassFX lastX") + "," + a.act("texture TextureVoidCompassFX lastZ");
            String none = b.act("texture TextureVoidCompassFX lastX") + "," + b.act("texture TextureVoidCompassFX lastZ");
            told(!carries.equals("-1") && without.equals("-1") && !at.equals("0.0,0.0") && none.equals("0.0,0.0"),
                    "the void compass of the one points to the monolith at 6,0: " + at + ", the other, who has none, " + none);
        });
    }

    /** One draws the bone bow whole at a cow; the other sees the arrow and the cow is hurt. */
    private void bow() {
        clear();
        then(() -> {
            for (int[] wall : new int[][] {{-1, 4}, {1, 4}, {0, 5}}) {
                for (int y = Y; y < Y + 2; y++) {
                    world.setBlock(wall[0], y, wall[1], 1, 0);
                }
            }
            world.setBlock(0, Y, 3, 20, 0);
            world.spawn("Cow", 0.5, Y, 4.5);
            give(a, 9, 262, 0, 8);
        });
        holds(a, own(2722) + ":0");
        then(() -> a.act("aim 0.5 " + (Y + 1.2) + " 4.5"));
        rest(3);
        then(() -> a.act("key -99 true"));
        rest(30);
        String[] seen = {""};
        then(() -> a.act("key -99 false"));
        int[] ticks = {40};
        until(40, () -> {
            for (String each : b.act("entities").split(" ")) {
                seen[0] = each.contains("Arrow") ? each : seen[0];
            }
            return ticks[0]-- < 0;
        }, () -> { });
        then(() -> {
            boolean cow = false;
            for (Object o : host.world.entities) {
                cow |= o instanceof net.minecraft.entity.mob.animal.CowEntity && Math.abs(((Entity) o).x) < 8
                        && Math.abs(((Entity) o).z) < 8;
            }
            int left = a.player().inventory.items[9].size;
            int worn = worn(a, a.player().inventory.selectedSlot);
            told(!cow && !seen[0].isEmpty() && worn > 0 && worn == 8 - left, "a bone bow held drawn shoots its own arrows: the cow is "
                    + (cow ? "there still" : "dead") + ", the other sees " + seen[0] + ", worn " + worn + ", arrows left " + left);
        });
    }

    private void dawn() {
        clear();
        then(() -> host.world.setTime(18000));
        rest(60);
        holds(a, own(2746) + ":0");
        then(() -> a.act("useitem"));
        int[] took = {0};
        until(2400, () -> took[0]++ > 20 && host.world.getTime() % 24000 < 2000, () -> { });
        rest(60);
        then(() -> {
            long time = host.world.getTime();
            long[] shown = {Long.parseLong(a.act("time")), Long.parseLong(b.act("time"))};
            told(time >= 24000 && time % 24000 < 3000 && Math.abs(shown[0] - time) < 100 && Math.abs(shown[1] - time) < 100
                            && a.player().inventory.items[a.player().inventory.selectedSlot] == null,
                    "a dawnstone at midnight, 18000: after " + took[0] + " ticks it is " + time + ", at the guests " + shown[0]
                            + " and " + shown[1] + ", what is left of it "
                            + a.player().inventory.items[a.player().inventory.selectedSlot]);
        });
    }

    private static final int[][] CARRIED = {{36, own(2699), 6}, {37, own(2698), 5}, {38, own(2697), 4}, {39, own(2696), 3},
            {0, own(2707), 77}, {9, own(2680), 7}, {10, own(2665), 4}, {11, own(2656), 2}, {12, own(2668), 0},
            {13, own(2678), 9}};

    /** A guest dies in the mod's armour with its things; all lies there for both to see, and it has all of it again. */
    private void death() {
        clear();
        then(() -> {
            for (int along = -8; along <= 8; along++) { // what falls rolls far, and over the floor's edge
                for (int side : new int[] {-8, 8}) {
                    world.setBlock(along, Y, side, 20, 0);
                    world.setBlock(side, Y, along, 20, 0);
                }
            }
            stand(a, 0.5, 0.5);
        });
        Map<String, Integer> before = new TreeMap<>();
        then(() -> {
            for (int[] each : CARRIED) {
                give(a, each[0], each[1], each[2], 1);
            }
        });
        rest(5);
        then(() -> {
            new HostedGame(host, a).enchant(0, 205, 1);
            new HostedGame(host, a).enchant(38, 0, 2);
            before.putAll(carried());
        });
        rest(20);
        then(() -> {
            told(seesOther(a) == null, "the guest's client shows what it has on: " + seesOther(a));
            stand(b, 7.4, 7.4); // out of reach of what falls
            a.player().health = 1;
            a.player().takeDamage(null, 6); // a greater blow wears the armour out, in Beta
        });
        rest(40);
        then(() -> {
            told(a.player().health <= 0 && carried().isEmpty(), "it dies, health " + a.player().health + ", and keeps nothing: "
                    + carried());
            Map<String, Integer> lies = new TreeMap<>();
            for (Object o : host.world.entities) {
                if (o instanceof ItemEntity) {
                    lies.merge(named(((ItemEntity) o).item), 1, Integer::sum);
                }
            }
            told(lies.equals(before), "all it had lies on the ground as it was: " + lies + " of " + before);
            a.act("respawn");
        });
        rest(20);
        for (int x = -7; x <= 7; x++) {
            for (int z = -7; z <= 7; z += 2) {
                int[] at = {x, z};
                then(() -> stand(a, at[0] + 0.5, at[1] + 0.5));
                rest(4);
            }
        }
        rest(20);
        then(() -> {
            StringBuilder left = new StringBuilder();
            for (Object o : host.world.entities) {
                if (o instanceof ItemEntity) {
                    left.append(' ').append(named(((ItemEntity) o).item)).append('@').append(Math.round(((Entity) o).x * 10) / 10.0).append(',')
                            .append(Math.round(((Entity) o).y * 10) / 10.0).append(',').append(Math.round(((Entity) o).z * 10) / 10.0);
                }
            }
            told(carried().equals(before) && a.player().health > 0, "it has all of it again: " + carried() + ", lying still:" + left
                    + ", the other has " + HostedGame.held(b.player()).replace("- ", ""));
            told(seesOther(a) == null, "and its client shows the same: " + seesOther(a));
        });
    }

    private Map<String, Integer> carried() {
        Map<String, Integer> out = new TreeMap<>();
        for (ItemStack[] part : new ItemStack[][] {a.player().inventory.items, a.player().inventory.armor}) {
            for (ItemStack stack : part) {
                if (stack != null) {
                    out.merge(named(stack), 1, Integer::sum);
                }
            }
        }
        return out;
    }

    /** The stack as its save has it, with its enchantments; armour wears of the blow that kills, and
     * the pickaxe mends itself. */
    private static String named(ItemStack stack) {
        net.minecraft.nbt.NbtCompound data = new net.minecraft.nbt.NbtCompound();
        stack.writeNbt(data);
        String tag = "";
        if (data.contains("tag") && data.getCompound("tag").contains("ench")) {
            net.minecraft.nbt.NbtList all = data.getCompound("tag").getList("ench");
            for (int i = 0; i < all.size(); i++) {
                net.minecraft.nbt.NbtCompound one = (net.minecraft.nbt.NbtCompound) all.get(i);
                tag += "+" + one.getShort("id") + "/" + one.getShort("lvl");
            }
        }
        boolean changes = stack.getItem() instanceof net.minecraft.item.ArmorItem || stack.id == CARRIED[4][1];
        return stack.id + (changes ? ":worn" : ":" + stack.getDamage()) + "*" + stack.size + tag;
    }

    private void holds(Mate mate, String item) {
        then(() -> {
            String[] of = item.split(":");
            mate.act("hold " + item + "*1");
            mate.player().inventory.items[mate.player().inventory.selectedSlot] = new ItemStack(Integer.parseInt(of[0]), 1,
                    Integer.parseInt(of[1]));
        });
        rest(3);
    }

    private static int worn(Mate mate, int slot) {
        ItemStack stack = mate.player().inventory.items[slot];
        return stack == null ? -1 : stack.getDamage();
    }

    private static void give(Mate mate, int slot, int id, int damage, int count) {
        ItemStack[] items = slot < 36 ? mate.player().inventory.items : mate.player().inventory.armor;
        items[slot % 36] = new ItemStack(id, count, damage);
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
