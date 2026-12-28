package lazuria.tests.accept.guest.together;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import lazuria.multiplayer.game.server.Host;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/**
 * One guest uses every item of the pack on the floor, each at a place of its own, another stands by: {@link #WAIT} ticks
 * later both see the host's blocks all about it. Many mods do more as a block is placed than set that one (a town hall
 * finds a place for a chest beside it), and a guest's own client does it too, at once and for itself.
 */
final class LaidPlay extends Script {
    /** Longer than the 80 ticks after which Beta's client takes back what it set by itself. */
    private static final int WAIT = 150;
    private static final int SPACE = 10;
    private static final int SIDE = 7;
    private static final int REACH = SIDE * SPACE / 2 + 1;
    private static final int HIGH = 8;
    /** What is told of one item, at most. */
    private static final int TOLD = 4;
    private final Mate a;
    private final Mate b;
    private final Set<String> twice = new HashSet<>();
    private int used;
    private int more;
    private int wrong;

    LaidPlay(Host host, List<Mate> mates) {
        super(host, mates);
        a = mates.get(0);
        b = mates.get(1);
        then(this::clear);
        join(a, 0.5, -1.5);
        join(b, 5.5, 5.5);
        then(this::clear);
        rest(100);
        then(() -> {
            List<int[]> items = items();
            for (int from = 0; from < items.size(); from += SIDE * SIDE) {
                batch(items.subList(from, Math.min(items.size(), from + SIDE * SIDE)));
            }
        });
        then(() -> {
            String what = "laid: " + used + " items used on the floor, " + more + " of them left more than one block";
            if (wrong == 0) {
                ok(what);
            } else {
                System.out.println("PLAY note " + what);
            }
        });
    }

    /** Each item and damage a player can hold, once by its name. */
    private static List<int[]> items() {
        List<int[]> out = new ArrayList<>();
        for (int id = 1; id < Item.BY_ID.length; id++) {
            Item item = Item.BY_ID[id];
            Set<String> names = new HashSet<>();
            int kinds = item == null || lazuria.core.KeptOut.contains(id) ? 0 : item.hasCustomData() ? 16 : 1;
            for (int meta = 0; meta < kinds; meta++) {
                try {
                    String key = String.valueOf(item.getTranslationKey(new ItemStack(id, 1, meta)));
                    String called = net.minecraft.locale.Language.getInstance().translateName(key);
                    // a damage without a name is none a player gets: Forestry's fourth engine stops the game
                    if (!unheld(id, meta) && names.add(key) && (meta == 0 || called != null && !called.trim().isEmpty())) {
                        out.add(new int[] {id, meta, 1});
                    }
                } catch (RuntimeException none) {
                    break; // no such damage
                }
            }
        }
        return out;
    }

    private static int at(int cell) {
        return (cell - SIDE / 2) * SPACE;
    }

    private void batch(List<int[]> items) {
        for (int i = 0; i < items.size(); i++) {
            int[] stack = items.get(i);
            int x = at(i % SIDE);
            int z = at(i / SIDE);
            then(() -> kept(stack, () -> place(stack, x, z)));
            rest(2);
        }
        then(() -> kept(items.get(0), () -> {
            a.act("close");
            twice.clear();
        }));
        rest(WAIT);
        then(() -> kept(items.get(0), () -> compare(items, false)));
        rest(8);
        then(() -> kept(items.get(0), () -> compare(items, true)));
        then(this::clear);
        rest(10);
    }

    /** An act that costs the guest its connection fails the item, and the guest comes back for the next. */
    private void kept(int[] stack, Act act) throws java.io.IOException {
        try {
            act.run();
        } catch (Mate.Lost lost) {
            told(stack, "the host let the guest go: " + lost.getMessage());
            a.left();
            a.ask("leave");
            rest(20);
            join(a, 0.5, -1.5);
        } catch (IllegalStateException error) { // the guest's own client failed at it
            told(stack, error.getMessage());
        }
    }

    private void told(int[] stack, String what) {
        wrong++;
        fail("laid: " + stack[0] + ":" + stack[1] + " " + Item.BY_ID[stack[0]].getTranslationKey(new ItemStack(stack[0], 1,
                stack[1])) + ": " + what);
    }

    private void place(int[] stack, int x, int z) {
        if (a.player().health <= 0) {
            a.act("respawn");
        }
        a.player().health = 20;
        a.act("close");
        stand(a, x + 0.5, z - 1.5);
        a.act("select 0");
        a.act("hold " + HostedGame.text(stack));
        a.player().inventory.items[0] = HostedGame.stack(stack);
        a.act("use " + x + " " + (Y - 1) + " " + z + " 1");
        used++;
    }

    /** What stands otherwise for a guest than on the host; told when it did at the look before too. */
    private void compare(List<int[]> items, boolean tell) {
        Map<Integer, List<String>> others = new TreeMap<>();
        Map<Integer, Integer> set = new TreeMap<>();
        for (int y = Y - 1; y < Y + HIGH; y++) {
            String line = "blocks " + -REACH + " " + y + " " + -REACH + " " + REACH;
            String[][] shown = {a.act(line).split(" "), b.act(line).split(" ")};
            for (int i = 0, x = -REACH; x <= REACH; x++) {
                for (int z = -REACH; z <= REACH; z++, i++) {
                    String hosts = world.block(x, y, z) + ":" + world.meta(x, y, z);
                    int cell = nearest(x) + SIDE * nearest(z);
                    if (y >= Y && !hosts.equals("0:0")) {
                        set.merge(cell, 1, Integer::sum);
                    }
                    if (same(hosts, shown[0][i]) && same(hosts, shown[1][i])) {
                        continue;
                    }
                    String what = x + " " + y + " " + z + " " + hosts + " " + shown[0][i] + " " + shown[1][i];
                    if (tell && twice.contains(what)) {
                        others.computeIfAbsent(cell, k -> new ArrayList<>()).add((x - at(cell % SIDE)) + "," + (y - Y) + ","
                                + (z - at(cell / SIDE)) + " is " + hosts + ", " + a.name + " (who placed it) sees "
                                + shown[0][i] + ", " + b.name + " " + shown[1][i]);
                    }
                    twice.add(what);
                }
            }
        }
        if (tell) {
            stores(others);
            more += (int) set.values().stream().filter(blocks -> blocks > 1).count();
            others.forEach((cell, what) -> told(cell < items.size() ? items.get(cell) : new int[] {1, 0}, what.size()
                    + " blocks: " + String.join("; ", what.subList(0, Math.min(TOLD, what.size())))));
        }
    }

    /** Each store about, which every client can be asked how much it holds. */
    private void stores(Map<Integer, List<String>> others) {
        for (Object each : new ArrayList<Object>(host.world.blockEntities)) {
            net.minecraft.block.entity.BlockEntity at = (net.minecraft.block.entity.BlockEntity) each;
            if (at.isRemoved() || host.world.getBlockEntity(at.x, at.y, at.z) != at || Math.abs(at.x) > REACH || Math.abs(at.z) > REACH || at.y < Y || at.y >= Y + HIGH) {
                continue;
            }
            String hosts = Saved.size(at);
            for (Mate mate : mates) {
                String shown = mate.act("size " + at.x + " " + at.y + " " + at.z);
                if (!shown.equals(hosts)) {
                    others.computeIfAbsent(nearest(at.x) + SIDE * nearest(at.z), k -> new ArrayList<>()).add("the store "
                            + at.getClass().getSimpleName() + " holds " + hosts + ", for " + mate.name + " " + shown);
                }
            }
        }
    }

    /** A fire is one whatever its age, which Beta's server tells nobody. */
    private static boolean same(String hosts, String shown) {
        return hosts.equals(shown) || hosts.startsWith("51:") && shown.startsWith("51:");
    }

    private static int nearest(int x) {
        return Math.max(0, Math.min(SIDE - 1, Math.floorDiv(x + SPACE / 2, SPACE) + SIDE / 2));
    }

    private void clear() {
        for (int y = Y - 1; y < Y + HIGH + 4; y++) {
            for (int x = -REACH - 1; x <= REACH + 1; x++) {
                for (int z = -REACH - 1; z <= REACH + 1; z++) {
                    int id = y < Y ? 1 : 0;
                    if (world.block(x, y, z) != id || world.meta(x, y, z) != 0) {
                        world.setBlock(x, y, z, id, 0);
                    }
                }
            }
        }
        for (Object each : new ArrayList<Object>(host.world.entities)) {
            if (!(each instanceof PlayerEntity)) {
                ((Entity) each).remove();
            }
        }
    }
}
