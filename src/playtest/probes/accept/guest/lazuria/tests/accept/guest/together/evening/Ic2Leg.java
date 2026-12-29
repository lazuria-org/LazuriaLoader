package lazuria.tests.accept.guest.together.evening;

import java.util.Collections;
import lazuria.tests.accept.guest.together.evening.RecipeBook.At;
import net.minecraft.item.ItemStack;

/**
 * IC2's first evening: a generator with coal, a cable, a macerator that makes two dusts of an iron ore and a furnace that
 * makes them ingots, then a mining drill charged in a BatBox, which digs.
 */
final class Ic2Leg implements Leg {
    private static final int Y = Workshop.Y;
    private static final int[] GENERATOR = {-6, Y, -6};
    private static final int[] CABLE = {-5, Y, -6};
    private static final int[] MACERATOR = {-4, Y, -6};
    /** On the cable's north side, its face, which gives its power out, away from it as the builder stands. */
    private static final int[] BATBOX = {-5, Y, -7};
    private static final int[] ROCK = {-2, Y, -5};
    private static final int GENERATOR_FUEL = 1;

    @Override
    public String name() {
        return "ic2";
    }

    @Override
    public void build(Workshop w) {
        w.make("blockGenerator", 1);
        w.make("itemCable", 1);
        w.make("blockMacerator", 1);
        walk(w);
        w.set("blockGenerator", GENERATOR[0], Y, GENERATOR[2]);
        w.set("itemCable", CABLE[0], Y, CABLE[2]);
        w.set("blockMacerator", MACERATOR[0], Y, MACERATOR[2]);
        ores(w, 4);
        w.h.then(() -> w.h.stand(Workshop.BUILDER, 0.5, Y, 0.5));
        w.make("blockBatBox", 1);
        w.make("item.itemToolDrill", 1);
        walk(w);
        w.set("blockBatBox", BATBOX[0], Y, BATBOX[2]);
        coal(w, 8);
        charge(w);
        dig(w);
    }

    @Override
    public String[] keeps() {
        return new String[] {"item.itemToolDrill"};
    }

    @Override
    public void again(Workshop w) {
        walk(w);
        ores(w, 2);
        w.h.then(() -> {
            for (int[] at : new int[][] {GENERATOR, CABLE, MACERATOR, BATBOX}) {
                w.seen(at[0], at[1], at[2]);
            }
        });
        dig(w);
    }

    private static void walk(Workshop w) {
        w.h.then(() -> w.h.stand(Workshop.BUILDER, -4.5, Y, -2.5));
    }

    private static void coal(Workshop w, int count) {
        w.h.then(() -> {
            w.have(Workshop.fuel(), count);
            w.open(Workshop.BUILDER, GENERATOR);
            w.put(Workshop.fuel(), w.shown(GENERATOR, GENERATOR_FUEL), count, w.own(Workshop.BUILDER));
            w.putBack(w.own(Workshop.BUILDER));
            w.same("with coal in the generator");
            w.h.act(Workshop.BUILDER, "close");
        });
        w.h.rest(20);
    }

    /** Iron ore through the macerator, its dust through a furnace. */
    private static void ores(Workshop w, int count) {
        coal(w, 4);
        w.place(At.MACERATOR, MACERATOR[0], MACERATOR[1], MACERATOR[2]);
        String[] dust = {null};
        w.h.then(() -> {
            RecipeBook.Way way = w.book.of(At.MACERATOR, "15:0");
            if (way == null) {
                w.h.fail("the macerator has no recipe for iron ore");
                return;
            }
            dust[0] = RecipeBook.key(way.result);
            w.have("15:0", count);
            new Ovens(w).run(At.MACERATOR, Collections.singletonList(MACERATOR), Collections.singletonList(new int[] {15, 0, 1}),
                    dust[0], count, way.result[2]);
        });
        w.h.then(() -> {
            if (dust[0] == null) {
                return;
            }
            int dusts = w.has(dust[0]);
            if (dusts < 2 * count) {
                w.h.fail(count + " iron ores made " + dusts + " dusts");
                return;
            }
            int before = w.has("265:0");
            new Ovens(w).run(At.FURNACE, w.places(At.FURNACE), Collections.singletonList(Workshop.split1(dust[0])), "265:0", dusts, 1);
            w.h.then(() -> {
                int ingots = w.has("265:0") - before;
                if (ingots == dusts) {
                    w.h.ok("ic2: " + count + " iron ores, macerated and smelted, are " + ingots + " ingots");
                } else {
                    w.h.fail(dusts + " dusts made " + ingots + " iron ingots");
                }
            });
        });
    }

    private static void charge(Workshop w) {
        w.h.then(() -> {
            String drill = drill(w);
            w.open(Workshop.BUILDER, BATBOX);
            w.put(drill, w.shown(BATBOX, 0), 1, w.own(Workshop.BUILDER));
            w.h.act(Workshop.BUILDER, "close");
        });
        w.h.until(3000, () -> charge(stored(w)) >= enough(stored(w)), () -> w.h.fail("the BatBox charged the drill with " + charge(stored(w))));
        w.h.then(() -> {
            w.open(Workshop.BUILDER, BATBOX);
            w.h.note("the drill has " + charge(stored(w)));
            w.h.act(Workshop.BUILDER, "click " + w.shown(BATBOX, 0) + " 0 false");
            w.putBack(w.own(Workshop.BUILDER));
            w.same("with the drill out of the BatBox");
            w.h.act(Workshop.BUILDER, "close");
        });
    }

    private static ItemStack stored(Workshop w) {
        return ((net.minecraft.inventory.Inventory) w.h.world().getBlockEntity(BATBOX[0], BATBOX[1], BATBOX[2])).getItem(0);
    }

    private static int charge(ItemStack stack) {
        return stack == null ? 0 : tagged(stack) ? Tagged.number(stack, "charge") : stack.getItem().getMaxDamage() - stack.getMetadata();
    }

    /** In 1.2.5 a tag holds the charge, in Beta the damage does, 50 EU each. */
    private static boolean tagged(ItemStack stack) {
        return Mods.there("ic2.common.TileEntityMacerator") || Mods.there("era125.ic2.common.TileEntityMacerator");
    }

    private static int enough(ItemStack stack) {
        return stack == null || tagged(stack) ? 1000 : 20;
    }

    private static String drill(Workshop w) {
        for (ItemStack stack : w.h.player(Workshop.BUILDER).inventory.items) {
            if (stack != null && "item.itemToolDrill".equals(stack.getItem().getTranslationKey(stack))) {
                return Workshop.key(stack);
            }
        }
        throw new IllegalStateException("the builder has no drill");
    }

    private static void dig(Workshop w) {
        w.h.then(() -> w.h.scene(ROCK[0], ROCK[1], ROCK[2], 1, 0));
        w.h.rest(10);
        int[] before = {0};
        w.h.then(() -> {
            w.hold(drill(w));
        });
        w.h.rest(3);
        w.h.then(() -> {
            before[0] = charge(w.h.player(Workshop.BUILDER).inventory.getSelectedItem());
            w.h.act(Workshop.BUILDER, "aim " + (ROCK[0] + 0.5) + " " + (Y + 0.5) + " " + (ROCK[2] + 0.5));
            w.h.act(Workshop.BUILDER, "startmining " + ROCK[0] + " " + Y + " " + ROCK[2] + " 1");
        });
        w.h.until(40, () -> {
            w.h.act(Workshop.BUILDER, "mining " + ROCK[0] + " " + Y + " " + ROCK[2] + " 1");
            return w.h.world().getBlock(ROCK[0], Y, ROCK[2]) == 0;
        }, () -> w.h.fail("the charged drill does not dig a stone in 40 ticks"));
        w.h.then(() -> {
            w.h.act(Workshop.BUILDER, "stopmining");
            int now = charge(w.h.player(Workshop.BUILDER).inventory.getSelectedItem());
            if (now < before[0]) {
                w.h.ok("ic2: the drill dug a stone for " + (before[0] - now) + " EU, " + now + " left");
            } else {
                w.h.fail("the drill's charge stays at " + now);
            }
        });
        w.h.rest(5);
        w.h.then(() -> w.same("having dug"));
    }
}
