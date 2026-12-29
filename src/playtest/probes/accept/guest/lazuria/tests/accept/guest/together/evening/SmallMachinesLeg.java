package lazuria.tests.accept.guest.together.evening;

import java.util.Arrays;
import java.util.List;

/**
 * The small machines of Beta mods that work by themselves on fuel: NetherCraft's furnace, the beekeeper's comb presser and
 * Fossil's analyzer and worktable. One player feeds each, the other takes out what it made; so again after the start.
 */
final class SmallMachinesLeg implements Leg {
    private static final int Y = Workshop.Y;
    private static final int Z = 18;

    /** A machine of the row, what it works on, its fuel ("" for none), where that lies, and where its product comes. */
    private static final class Small {
        final String block;
        final String of;
        final String fuel;
        final int[] made;
        final int ticks;
        /** How many of its fuel one product takes. */
        final int burns;
        final int[] at;

        Small(String block, int x, String of, String fuel, int burns, int ticks, int... made) {
            this.block = block;
            this.of = of;
            this.fuel = fuel;
            this.made = made;
            this.ticks = ticks;
            this.burns = burns;
            at = new int[] {x, Y, Z};
        }
    }

    private static final List<Small> ALL = Arrays.asList(
            new Small("tile.inactivefurnace", -8, "15:0", "263:0", 1, 600, 2),
            new Small("tile.CombPresser", -6, "comb.honey", "", 0, 600, 1, 2),
            new Small("tile.analyzerIdle", -4, "item.biofossil", "", 0, 600, 9, 10, 11, 12),
            new Small("tile.worktableIdle", -2, "item.Brokensword", "item.relic", 10, 3500, 2));

    @Override
    public String name() {
        return "smallmachines";
    }

    @Override
    public String needs() {
        return "tile.analyzerIdle";
    }

    @Override
    public void build(Workshop w) {
        for (Small each : ALL) { // each has recipes of things that are found: the machine itself is had
            w.h.then(() -> {
                w.book.raw(w.thing(each.block), 5);
                w.book.raw(w.thing(each.of), 5);
                if (!each.fuel.isEmpty()) {
                    w.book.raw(w.thing(each.fuel), 5);
                }
                w.book.reckon();
                w.have(w.thing(each.block), 1);
            });
            w.stand(each.at[0] + 0.5, Z - 2.5);
            w.set(each.block, each.at[0], Y, Z);
            run(w, each);
        }
    }

    @Override
    public void again(Workshop w) {
        for (Small each : ALL) {
            w.h.then(() -> {
                w.book.raw(w.thing(each.of), 5);
                w.book.raw(each.fuel.isEmpty() ? "263:0" : w.thing(each.fuel), 5);
                w.book.reckon();
            });
            w.stand(each.at[0] + 0.5, Z - 2.5);
            run(w, each);
        }
    }

    private static void run(Workshop w, Small each) {
        w.fill(each.at, 0, each.of, 1);
        if (!each.fuel.isEmpty()) {
            w.fill(each.at, 1, each.fuel, each.burns);
        }
        w.h.until(each.ticks, () -> made(w, each) != null, () -> w.h.fail("no product of " + each.of + " in " + each.block
                + " in " + each.ticks + " ticks"));
        w.h.rest(3);
        w.h.then(() -> {
            w.seen(each.at[0], Y, Z);
            String made = made(w, each);
            if (made == null) {
                return;
            }
            int there = w.holds(each.at, made);
            int got = w.takes(Workshop.OTHER, each.at, made);
            if (got == there && got > 0) {
                w.h.ok("smallmachines: the other player took " + got + " " + RecipeBook.name(Workshop.split(made)) + " out of " + each.block);
            } else {
                w.h.fail("the other player took " + got + " of " + there + " " + made + " out of " + each.block);
            }
        });
    }

    private static String made(Workshop w, Small each) {
        net.minecraft.inventory.Inventory store = (net.minecraft.inventory.Inventory) w.h.world().getBlockEntity(each.at[0], Y, Z);
        for (int slot : each.made) {
            if (store != null && slot < store.getSize() && store.getItem(slot) != null) {
                return Workshop.key(store.getItem(slot));
            }
        }
        return null;
    }
}
