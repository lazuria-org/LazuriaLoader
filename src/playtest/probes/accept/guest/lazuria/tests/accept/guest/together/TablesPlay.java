package lazuria.tests.accept.guest.together;

import java.util.List;
import java.util.Map;
import lazuria.multiplayer.game.server.Host;
import net.minecraft.block.Block;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;

/**
 * Two guests at one crafting machine whose grid is its own (Beta BuildCraft's auto workbench, MineFactory's crafter; {@code guests125 --play=tables}): both have it open, each takes
 * what the other laid, what the grid makes is taken once, one closes while the other stays, one leaves the game and one
 * dies with it open. The planks and what is made of them are counted each time, and each sees the grid as it is.
 */
final class TablesPlay extends Script {
    private static final int PLANKS = 5;
    private static final int STICK = 280;
    private static final int GRID = 9;
    private static final int WORKBENCH = 58;
    private static final int IRON = 265;
    private static final int COAL = 263;
    /** The machines, by their block's class and damage, and where in the menu the grid begins and the bag. */
    private static final Object[][] ALL = {{"factory.BlockAutoWorkbench", 0, 0, 10}, {"blocks.BlockFactoryMachine", 8, 8, 19}};
    private final Mate a;
    private final Mate b;
    private Map<String, Long> before;
    private int id;
    private int meta;
    /** The place before the grid's first. */
    private int grid;
    private int result;
    private int own;
    private String at;

    TablesPlay(Host host, List<Mate> mates) {
        super(host, mates);
        a = mates.get(0);
        b = mates.get(1);
        then(this::floor);
        join(a, 0.5, -1.5);
        join(b, 0.5, 2.5);
        then(this::floor);
        rest(70);
        for (Object[] each : ALL) {
            then(() -> machine((String) each[0], (Integer) each[1], (Integer) each[2], (Integer) each[3]));
        }
        then(this::tool);
    }

    /**
     * Classic Equivalent Exchange's stone makes seven refined iron of seven iron and a coal at the game's own table, and
     * stays in the grid: it falls out as the table closes, once, and its player picks it up.
     */
    private void tool() {
        int stone = 0;
        for (int i = 256; i < net.minecraft.item.Item.BY_ID.length; i++) {
            net.minecraft.item.Item item = net.minecraft.item.Item.BY_ID[i];
            // EE2's, of 1.2.5, makes no refined iron
            stone = item != null && item.getClass().getName().equals("ItemPhilosopherStone") && i > stone ? i : stone;
        }
        if (stone == 0) {
            System.out.println("PLAY note tables: the pack has no philosopher's stone");
            return;
        }
        String kind = stone + ":0";
        int[] of = {stone, 0, 1};
        then(() -> {
            mates.forEach(mate -> mate.act("close"));
            floor();
            world.setBlock(0, Y, 0, WORKBENCH, 0);
            java.util.Arrays.fill(a.player().inventory.items, null);
            a.act("hold -");
            stand(a, 0.5, -1.5);
            stand(b, 6.5, 6.5);
            new HostedGame(host, a).give(9, new int[] {IRON, 0, 7});
            new HostedGame(host, a).give(10, new int[] {COAL, 0, 1});
            new HostedGame(host, a).give(11, of);
        });
        open(a);
        then(() -> {
            before = count();
            a.act("click 10 0 false");
            for (int slot = 1; slot <= 7; slot++) {
                a.act("click " + slot + " 1 false");
            }
            a.act("click 11 0 false");
            a.act("click 8 0 false");
            a.act("click 12 0 false");
            a.act("click 9 0 false");
            a.act("click 0 0 true");
        });
        rest(3);
        then(() -> {
            Map<String, Long> changed = changed(before, count());
            check(kind + " made refined iron: " + changed, changed.getOrDefault(IRON + ":0", 0L) == -7);
            check(kind + " is there while the table is open", !changed.containsKey(kind));
            a.act("close");
        });
        rest(3);
        then(() -> check(kind + " is there once, as the table closed", !changed(before, count()).containsKey(kind)));
        rest(80);
        then(() -> {
            int has = 0;
            for (ItemStack stack : a.player().inventory.items) {
                has += stack != null && (stack.id + ":" + stack.getMetadata()).equals(kind) ? stack.size : 0;
            }
            check(kind + " is back in its player's pack: " + has, has == 1);
            String other = seesOther(a);
            check(kind + ", its player sees its pack as it is" + (other == null ? "" : ": " + other), other == null);
        });
    }

    private void machine(String block, int damage, int before, int bag) {
        id = 0;
        for (int i = 1; i < Block.BY_ID.length; i++) {
            id = Block.BY_ID[i] != null && Block.BY_ID[i].getClass().getName().endsWith(block) ? i : id;
        }
        if (id == 0) {
            System.out.println("PLAY note tables: the pack has no " + block);
            return;
        }
        meta = damage;
        grid = before;
        result = before == 0 ? 0 : before + 10;
        own = bag;
        at = id + ":" + meta + " ";
        then(() -> {
            both();
            made();
            closed();
            away();
            dead();
        });
    }

    private void set() {
        then(() -> {
            mates.forEach(mate -> mate.act("close"));
            floor();
            for (Object each : host.world.entities.toArray()) {
                if (each != a.player() && each != b.player()) {
                    ((net.minecraft.entity.Entity) each).remove();
                }
            }
            world.setBlock(0, Y, 0, id, meta);
            for (Mate mate : mates) {
                java.util.Arrays.fill(mate.player().inventory.items, null);
                mate.player().inventory.setCursorItem(null);
                mate.act("hold -");
            }
            stand(a, 0.5, -1.5);
            stand(b, 0.5, 2.5);
            new HostedGame(host, a).give(9, new int[] {PLANKS, 0, 16});
        });
        rest(3);
        then(() -> before = things());
        open(a);
        open(b);
    }

    private void open(Mate mate) {
        then(() -> {
            mate.act("select 8");
            mate.act("use 0 " + Y + " 0 1");
        });
        rest(3);
    }

    /** One lays eight planks and the other finds them, takes them and lays them elsewhere. */
    private void both() {
        set();
        then(() -> {
            click(a, own, 0);
            click(a, grid + 1, 0);
        });
        rest(3);
        alike("one laid its planks");
        then(() -> { // at once, before the host heard of either
            a.ask("click " + (grid + 1) + " 0 false");
            b.ask("click " + (grid + 1) + " 0 false");
            a.handle();
            b.handle();
        });
        rest(3);
        alike("both took the same stack");
        then(() -> {
            click(b, grid + 2, 0);
            click(a, grid + 3, 0);
        });
        rest(3);
        alike("each laid what it had");
    }

    /** Two planks over one another are four sticks: both take them at once, and one has them. */
    private void made() {
        set();
        then(() -> {
            click(a, own, 0);
            click(a, grid + 1, 1);
            click(a, grid + 4, 1);
            click(a, own, 0);
        });
        rest(3);
        then(() -> {
            before = things();
            a.ask("click " + result + " 0 false");
            b.ask("click " + result + " 0 false");
            a.handle();
            b.handle();
        });
        rest(3);
        then(() -> {
            Map<String, Long> changed = changed(before, things());
            boolean once = changed.getOrDefault(PLANKS + ":0", 0L) == -2 && changed.getOrDefault(STICK + ":0", 0L) == 4;
            check(at + "both took what two planks make: " + changed, once);
            before = things();
        });
        same("both took what two planks make");
    }

    private void closed() {
        set();
        then(() -> {
            click(a, own, 0);
            click(a, grid + 1, 0);
            b.act("close");
        });
        rest(3);
        then(() -> click(a, grid + 1, 1));
        rest(3);
        then(() -> a.act("close"));
        rest(3);
        counted("one closed, the other went on and closed later");
        open(b);
        alike("opened again");
    }

    private void away() {
        set();
        then(() -> {
            click(a, own, 0);
            click(a, grid + 1, 1);
            a.leave();
        });
        until(200, a::gone, () -> fail("tables: the host never let the guest go"));
        rest(3);
        then(() -> click(b, grid + 1, 0));
        rest(3);
        join(a, 0.5, -1.5);
        rest(3);
        counted("one left with a stack on its cursor, the other took on");
    }

    private void dead() {
        set();
        then(() -> {
            click(a, own, 0);
            click(a, grid + 1, 1);
            a.player().takeDamage(null, 1000);
        });
        rest(3);
        then(() -> click(b, grid + 1, 0));
        rest(3);
        counted("one died with a stack on its cursor, the other took on");
        then(() -> a.act("respawn"));
        until(200, () -> a.player().health > 0, () -> fail("tables: the guest did not come back to life"));
        rest(5);
    }

    private void click(Mate mate, int slot, int button) {
        mate.act("click " + slot + " " + button + " false");
    }

    private void alike(String when) {
        counted(when);
        same(when);
    }

    private void counted(String when) {
        then(() -> {
            Map<String, Long> changed = changed(before, things());
            check(at + when + ", the count holds" + (changed.isEmpty() ? "" : ": " + changed), changed.isEmpty());
            before = things();
        });
    }

    private void same(String when) {
        then(() -> {
            for (Mate mate : mates) {
                String other = seesOther(mate);
                check(at + when + ", " + mate.name + " sees the grid as it is" + (other == null ? "" : ": " + other), other == null);
            }
            BlockEntity table = host.world.getBlockEntity(0, Y, 0);
            for (int i = 0; table instanceof Inventory && i < ((Inventory) table).getSize(); i++) {
                ItemStack stack = ((Inventory) table).getItem(i);
                if (stack != null && stack.size <= 0) {
                    fail("tables: " + at + when + ", a stack of " + stack.size + " lies in the grid");
                }
            }
        });
    }

    /** Of the planks and the sticks alone, wherever they are: leaves drop saplings in the world below. */
    private Map<String, Long> things() {
        Map<String, Long> out = new java.util.TreeMap<>(count());
        out.keySet().removeIf(item -> !item.equals(PLANKS + ":0") && !item.equals(STICK + ":0"));
        BlockEntity table = host.world.getBlockEntity(0, Y, 0);
        for (int i = table instanceof Inventory ? ((Inventory) table).getSize() : 0; table != null && i < 2 * GRID; i++) {
            ItemStack stack;
            try { // the crafter does not tell of the places of its pattern
                stack = ((Inventory) table).getItem(i);
            } catch (ArrayIndexOutOfBoundsException none) {
                break;
            }
            if (stack != null) {
                out.merge(stack.id + ":" + stack.getMetadata(), (long) stack.size, Long::sum);
            }
        }
        return out;
    }

    private static void check(String what, boolean holds) {
        if (holds) {
            ok("tables: " + what);
        } else {
            fail("tables: " + what);
        }
    }
}
