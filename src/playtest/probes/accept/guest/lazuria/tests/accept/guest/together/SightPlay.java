package lazuria.tests.accept.guest.together;

import java.util.Arrays;
import java.util.List;
import java.util.TreeMap;
import java.util.TreeSet;
import lazuria.multiplayer.game.server.Host;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.mob.MobEntity;

/**
 * What the one guest sees of what Thaumcraft does at the hand of the other: a flame, a spark or a beam the mod shows to
 * the one must be shown to the other beside it. A player alone has the whole of it drawn before it.
 */
final class SightPlay extends Script {
    private final Mate a;
    private final Mate b;
    private final List<TreeMap<String, Integer>> seen = Arrays.asList(new TreeMap<>(), new TreeMap<>());

    /** What a seal works on, kept where it was put: a cow that walked off was healed by none. */
    private MobEntity cow;

    SightPlay(Host host, List<Mate> mates) {
        super(host, mates);
        a = mates.get(0);
        b = mates.get(1);
        then(this::floor);
        join(a, 0.5, -3.5);
        join(b, 3.5, -3.5);
        rest(70); // Beta lets nothing hurt a guest in its first 60 ticks
        crucible();
        infuser();
        brazier();
        seal("fire", 4, 4);
        seal("lightning", 1, 4);
        seal("cold", 2, 1);
        seal("healing", 2, 0);
        wand("fire", own(2662));
        wand("lightning", own(2663));
        wand("water", own(2745));
        hole();
    }

    /** The scene's floor is bare and nothing of the one before is left on it. */
    private void clear() {
        then(() -> {
            cow = null;
            for (Mate mate : mates) {
                Arrays.fill(mate.player().inventory.items, null);
                mate.act("key -99 false");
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
        rest(60);
        then(() -> seen.forEach(TreeMap::clear));
    }

    /** Looks on for so many ticks, then tells what each saw and whether one was shown a kind the other was not. */
    private void watch(String what, int ticks) {
        int[] left = {ticks};
        until(ticks, () -> {
            if (cow != null && !cow.removed && Math.abs(cow.x - 3.5) + Math.abs(cow.z - 0.5) > 0.5) {
                cow.setPosition(3.5, cow.y, 0.5);
            }
            for (int i = 0; i < 2; i++) {
                for (String kind : mates.get(i).act("effects").split(" ")) {
                    if (!kind.isEmpty()) {
                        seen.get(i).merge(kind.split("=")[0], Integer.parseInt(kind.split("=")[1]), Math::max);
                    }
                }
            }
            return left[0]-- < 0;
        }, () -> { });
        then(() -> {
            TreeSet<String> kinds = new TreeSet<>(seen.get(0).keySet());
            TreeSet<String> others = new TreeSet<>(seen.get(1).keySet());
            if (kinds.size() > 1 || others.size() > 1) { // the game's own fly about any fire
                kinds.remove("~");
                others.remove("~");
            }
            boolean both = kinds.equals(others);
            String told = what + ": " + a.name + " is shown " + seen.get(0) + ", " + b.name + " " + seen.get(1);
            if (both && !kinds.isEmpty()) {
                ok(told);
            } else {
                fail(told);
            }
        });
    }

    private void crucible() {
        clear();
        int[] gone = {-1, -1, -1};
        then(() -> {
            world.setBlock(0, Y - 1, 0, 11, 0);
            world.setBlock(0, Y, 0, own(242), 0);
        });
        rest(200);
        then(() -> world.drop(0.5, Y + 1.2, 0.5, new int[] {264, 0, 12}));
        int[] tick = {0};
        until(2000, () -> {
            tick[0]++;
            String own = Sights.drops(host.world, 0.5, Y, 0.5);
            String[] drops = {own, a.act("drops"), b.act("drops")};
            for (int i = 0; i < 3; i++) {
                if (drops[i].equals("{}")) {
                    gone[i] = gone[i] < 0 ? tick[0] : gone[i];
                } else {
                    gone[i] = tick[0] < 10 ? -1 : gone[i];
                }
            }
            return gone[0] > 0 && gone[1] > 0 && gone[2] > 0;
        }, () -> { });
        then(() -> {
            boolean good = gone[0] > 0 && Math.abs(gone[1] - gone[0]) <= 25 && Math.abs(gone[2] - gone[0]) <= 25;
            String told = "the crucible melts the stack at tick " + gone[0] + ", the guests lose it from sight at " + gone[1]
                    + " and " + gone[2];
            if (good) {
                ok(told);
            } else {
                fail(told);
            }
        });
        then(() -> world.drop(0.5, Y + 1.2, 0.5, new int[] {264, 0, 12}));
        watch("a crucible at work", 200);
    }

    private void infuser() {
        clear();
        then(() -> {
            world.setBlock(0, Y - 1, 0, 11, 0);
            world.setBlock(0, Y, 0, own(242), 0);
            world.setBlock(1, Y, 0, own(243), 0);
            world.setBlock(2, Y, 0, own(244), 1);
            world.put(2, Y, 0, 2, new int[] {own(2656), 0, 8});
            world.put(2, Y, 0, 3, new int[] {own(2661), 0, 8});
            world.put(2, Y, 0, 4, new int[] {326, 0, 1});
        });
        rest(200);
        then(() -> world.drop(0.5, Y + 1.2, 0.5, new int[] {264, 0, 12}));
        watch("an infuser at work", 600);
    }

    private void brazier() {
        clear();
        then(() -> {
            world.setBlock(0, Y, 0, own(242), 11);
            world.put(0, Y, 0, 0, new int[] {own(2660), 19, 2});
        });
        watch("a soul brazier", 200);
    }

    private void seal(String what, int first, int second) {
        clear();
        then(() -> world.setBlock(-1, Y, 0, 1, 0));
        for (String item : new String[] {own(2658) + ":0", own(2659) + ":" + first, own(2659) + ":" + second}) {
            then(() -> {
                String[] of = item.split(":");
                a.act("hold " + item + "*1");
                a.player().inventory.items[a.player().inventory.selectedSlot] = new net.minecraft.item.ItemStack(
                        Integer.parseInt(of[0]), 1, Integer.parseInt(of[1]));
            });
            rest(2);
            then(() -> a.act("use " + (item.equals(own(2658) + ":0") ? "-1 " + Y + " 0 5" : "0 " + Y + " 0 1")));
            rest(2);
        }
        rest(60); // a seal with its first rune alone does something else, which each client shows by chance
        then(() -> {
            seen.forEach(TreeMap::clear);
            world.spawn("Cow", 3.5, Y, 0.5);
            for (Object o : host.world.entities) {
                if (o instanceof MobEntity && o != a.player() && o != b.player()) {
                    cow = (MobEntity) o;
                    cow.health = 5;
                }
            }
        });
        watch("a seal of " + what, 300);
    }

    private void wand(String what, int id) {
        clear();
        then(() -> {
            a.act("hold " + id + ":0*1");
            a.player().inventory.items[a.player().inventory.selectedSlot] = new net.minecraft.item.ItemStack(id, 1, 0);
            world.spawn("Cow", 0.5, Y, 1.5);
        });
        rest(3);
        then(() -> a.act("aim 0.5 " + (Y + 0.8) + " 1.5"));
        rest(3);
        then(() -> a.act("key -99 true"));
        watch("the other's wand of " + what, 60);
        then(() -> a.act("key -99 false"));
        StringBuilder after = new StringBuilder();
        for (int i = 0; i < 6; i++) {
            rest(10);
            then(() -> after.append(" | ").append(a.act("effects")).append(" and ").append(b.act("effects")));
        }
        then(() -> System.out.println("PLAY note once the button is up, each ten ticks:" + after));
    }

    private void hole() {
        clear();
        then(() -> {
            for (int x = -1; x <= 1; x++) {
                for (int y = 0; y < 3; y++) {
                    world.setBlock(x, Y + y, 0, 4, 0);
                }
            }
            a.act("hold " + own(2672) + ":0*1");
            a.player().inventory.items[a.player().inventory.selectedSlot] = new net.minecraft.item.ItemStack(own(2672), 1, 0);
            stand(a, 0.5, -1.5);
        });
        rest(3);
        then(() -> a.act("use 0 " + (Y + 1) + " 0 2"));
        rest(5);
        then(() -> {
            String layer = "blocks -1 " + (Y + 1) + " 0 1";
            String told = "a portable hole opened by the one is open to the other: " + a.act(layer) + " and " + b.act(layer)
                    + ", block " + world.block(0, Y + 1, 0);
            if (world.block(0, Y + 1, 0) != 4 && a.act(layer).equals(b.act(layer))) {
                ok(told);
            } else {
                fail(told);
            }
        });
    }
}
