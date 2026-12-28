package lazuria.tests.accept.guest.together;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import lazuria.multiplayer.game.server.Host;
import lazuria.tests.accept.guest.PackPlay;
import net.minecraft.entity.ItemEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;

/**
 * A guest that holds the items of {@code accept.items} ({@code id:damage*count,...}), some with data of their own, dies,
 * comes back to life and picks them up: each stack with its data, none lost and none twice, on the host and on the
 * guest's client. Then each item whose use opens a screen goes away with its screen open, as when its owner dies: the
 * guest closes it and is still in the world.
 */
final class DeathPlay extends Script {
    private final Mate a;
    private final String[] items = System.getProperty("accept.items").split(",");
    private Map<String, Long> held;
    private int opened;
    /** What fell as the guest died: some of it rolls off the floor, and is not lost for that. */
    private final List<ItemEntity> fell = new java.util.ArrayList<>();

    DeathPlay(Host host, List<Mate> mates) {
        super(host, mates);
        a = mates.get(0);
        then(this::floor);
        for (int i = 0; i < mates.size(); i++) {
            join(mates.get(i), i == 0 ? 0.5 : 60.5, i == 0 ? -1.5 : 0.5);
        }
        then(this::floor);
        rest(70); // a new player takes no damage for its first 60 ticks
        for (int from = 0; from < items.length; from += 36) {
            int first = from;
            then(() -> death(first));
        }
        for (String item : new java.util.LinkedHashSet<>(java.util.Arrays.asList(items))) {
            then(() -> goneWhileOpen(item.split("[:*]")));
        }
        then(() -> System.out.println("PLAY note " + opened + " items opened a screen and went away under it"));
    }

    private void goneWhileOpen(String[] f) {
        int[] stack = {PackPlay.now(Integer.parseInt(f[0])), Integer.parseInt(f[1]), 1};
        new HostedGame(host, a).hold(stack);
        a.act("useitem");
        if (a.player().menu == a.player().playerMenu && a.player().guest.screen == null) {
            return;
        }
        opened++;
        java.util.Arrays.fill(a.player().inventory.items, null);
        rest(2);
        then(() -> a.act("close"));
        rest(2);
        then(() -> {
            if (a.gone() || a.player().menu != a.player().playerMenu) {
                fail("the screen of " + HostedGame.text(stack) + " does not close once it is gone");
            }
            a.act("hold -");
        });
    }

    private void death(int from) {
        ItemStack[] inventory = a.player().inventory.items;
        for (int i = 0; i < 36; i++) {
            String[] f = from + i < items.length ? items[from + i].split("[:*]") : null;
            inventory[i] = f == null ? null : new ItemStack(PackPlay.now(Integer.parseInt(f[0])), Integer.parseInt(f[2]),
                    Integer.parseInt(f[1]));
            if (i % 3 == 0 && inventory[i] != null) { // data of its own, as a backpack or a bee keeps it
                NbtCompound data = new NbtCompound();
                inventory[i].writeNbt(data);
                NbtCompound tag = new NbtCompound();
                tag.putInt("LazuriaTest", from + i);
                data.putCompound("tag", tag);
                inventory[i].readNbt(data);
            }
        }
        held = stacks(inventory);
        rest(70);
        then(() -> {
            String other = seesOther(a);
            if (other != null) {
                fail("before its death the guest sees another " + other);
            }
            a.player().takeDamage(null, 1000);
        });
        rest(10);
        then(() -> {
            compare("on the ground", ground());
            String data = Tags.ground(host.world);
            String shown = a.act("ground");
            if (shown.equals(data)) {
                ok("the guest sees the data of what lies there: " + data.split(",").length + " stacks");
            } else {
                fail("on the ground, data " + data + ", the guest sees " + shown);
            }
            fell.clear();
            for (Object o : host.world.entities) {
                if (o instanceof ItemEntity && near((ItemEntity) o)) {
                    fell.add((ItemEntity) o);
                }
            }
            for (ItemStack left : a.player().inventory.items) {
                if (left != null) {
                    fail("dead, the guest still holds " + HostedGame.text(HostedGame.triple(left)));
                }
            }
            if (from > 0) {
                a.act("respawn");
            }
        });
        if (from == 0) { // it looks at its death screen for more than a minute first
            rest(1300);
            then(() -> a.act("respawn"));
        }
        until(200, () -> a.player().health > 0, () -> fail("the guest did not come back to life"));
        rest(40);
        then(() -> {
            String other = seesOther(a);
            if (other != null) {
                fail("back to life the guest sees another " + other);
            }
        });
        for (int step = 0; step < 25; step++) { // the drops lie about where it fell: it walks over them
            double x = step % 5 * 1.5 - 2.5;
            double z = step / 5 * 1.5 - 4.5;
            then(() -> stand(a, x, z));
            rest(6);
        }
        then(() -> {
            Map<String, Long> all = stacks(a.player().inventory.items);
            for (Mate other : mates) { // one that stands near picks some up: none is lost
                if (other != a) {
                    stacks(other.player().inventory.items).forEach((stack, n) -> all.merge(stack, n, Long::sum));
                    java.util.Arrays.fill(other.player().inventory.items, null);
                }
            }
            ground().forEach((stack, n) -> all.merge(stack, n, Long::sum));
            fell.removeIf(item -> item.removed || near(item));
            fell.forEach(item -> add(all, item.item));
            System.out.println("PLAY note " + fell.size() + " stacks fell off the floor");
            compare("picked up again", all);
            String other = seesOther(a);
            if (other != null) {
                fail("after picking up the guest sees another " + other);
            }
            System.out.println("PLAY note " + ground().size() + " kinds of stack stay on the ground");
            for (Object o : host.world.entities.toArray()) {
                if (o instanceof ItemEntity) {
                    ((ItemEntity) o).remove();
                }
            }
        });
    }

    private void compare(String where, Map<String, Long> now) {
        Map<String, Long> changed = changed(held, now);
        Map<String, Long> strange = new TreeMap<>(changed); // never held: dropped by the world about, no copy
        strange.keySet().removeIf(stack -> held.containsKey(stack) || held.keySet().stream().anyMatch(h -> h.startsWith(
                stack.replaceAll("^(\\d+:\\d+).*", "$1"))));
        changed.keySet().removeAll(strange.keySet());
        if (!strange.isEmpty()) {
            System.out.println("PLAY note " + where + ", not the guest's: " + strange);
        }
        for (String stack : changed.keySet()) { // where in the loaded world its item is, if anywhere
            int id = Integer.parseInt(stack.substring(0, stack.indexOf(':')));
            StringBuilder found = new StringBuilder();
            for (Object o : host.world.entities) {
                if (o instanceof ItemEntity && ((ItemEntity) o).item.id == id) {
                    ItemEntity e = (ItemEntity) o;
                    found.append(' ').append(HostedGame.text(HostedGame.triple(e.item))).append(e.removed ? " removed" : "")
                            .append(" at ").append((int) e.x).append(',').append((int) e.y).append(',').append((int) e.z);
                }
            }
            for (Mate mate : mates) {
                for (ItemStack[] part : new ItemStack[][] {mate.player().inventory.items, mate.player().inventory.armor}) {
                    for (ItemStack own : part) {
                        found.append(own == null || own.id != id ? "" : " " + mate.name + " holds " + HostedGame.text(
                                HostedGame.triple(own)));
                    }
                }
            }
            System.out.println("PLAY note " + where + ", " + stack + " is:" + (found.length() == 0 ? " nowhere" : found));
        }
        if (changed.isEmpty()) {
            ok(held.size() + " kinds of stack " + where);
        } else {
            fail(where + ": " + changed);
        }
    }

    /** About where it died, not what leaves and grass drop in the world below. */
    private static boolean near(ItemEntity item) {
        return !item.removed && item.y > Y - 4 && Math.abs(item.x) < 32.0 && Math.abs(item.z) < 32.0;
    }

    private Map<String, Long> ground() {
        Map<String, Long> out = new TreeMap<>();
        for (Object o : host.world.entities) {
            if (o instanceof ItemEntity && near((ItemEntity) o)) {
                add(out, ((ItemEntity) o).item);
            }
        }
        return out;
    }

    private static Map<String, Long> stacks(ItemStack[] inventory) {
        Map<String, Long> out = new TreeMap<>();
        for (ItemStack stack : inventory) {
            add(out, stack);
        }
        return out;
    }

    /** Items by number, damage and data: a stack may split or merge, an item may not. */
    private static void add(Map<String, Long> out, ItemStack stack) {
        if (stack != null) {
            ItemStack one = stack.copy();
            one.size = 1;
            out.merge(stack.id + ":" + stack.getMetadata() + Tags.data(one), (long) stack.size, Long::sum);
        }
    }
}
