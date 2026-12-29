package lazuria.tests.accept.guest.together.evening;

import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.List;
import lazuria.tests.accept.guest.together.evening.RecipeBook.At;
import net.minecraft.block.Block;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/** Thaumcraft's own ways of making things, each by a player's hand: melting, infusing, researching, a recipe once learnt. */
final class ThaumBench {
    private static final int EACH = 100;
    private static final float SOME = 50.0F;
    private static final int PAPER = 3;
    private static final int FOUND = 4;
    /** What a beginner burns in the crucible: the mod says what each is worth. */
    private static final String[] FUEL = {"263:0", "17:0", "331:0", "348:0", "266:0", "265:0", "87:0"};
    final Workshop w;
    final Hands h;
    private final int[] crucible;
    private String fuel;
    private int falls;

    ThaumBench(Workshop w, int[] crucible) {
        this.w = w;
        this.h = w.h;
        this.crucible = crucible;
    }

    static Class<?> type(String name) {
        for (String each : new String[] {name, "era125." + name}) {
            try {
                return Class.forName(each);
            } catch (ClassNotFoundException absent) {
                // not under this name
            }
        }
        throw new IllegalStateException("no class " + name);
    }

    /** The mod's thing by the field that holds it: a pack may have moved its number. */
    static String of(String field, int meta) {
        Object held = held("mod_ThaumCraft", field, null);
        return (held instanceof Block ? ((Block) held).id : ((Item) held).id) + ":" + meta;
    }

    static Object held(String type, String field, Object of) {
        for (Class<?> at = of == null ? type(type) : of.getClass(); at != null; at = at.getSuperclass()) {
            try {
                Field found = at.getDeclaredField(field);
                found.setAccessible(true);
                return found.get(of);
            } catch (NoSuchFieldException above) {
                // a parent's
            } catch (IllegalAccessException closed) {
                throw new IllegalStateException(closed);
            }
        }
        throw new IllegalStateException(type + " has no " + field);
    }

    private static Object ask(String type, String method, Class<?>[] takes, Object of, Object... with) {
        try {
            return type(type).getMethod(method, takes).invoke(of, with);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(type + "." + method, error);
        }
    }

    static List<?> known() {
        return (List<?>) held("thaumcraft.api.ThaumCraftApi", "Research", null);
    }

    /** The pure vis in the crucible: an infuser takes no other, and half of all that melts is tainted. */
    float vis() {
        Object at = h.world().getBlockEntity(crucible[0], crucible[1], crucible[2]);
        return at == null ? -1.0F : (Float) held(null, "pureVis", at);
    }

    private float most() {
        return (Float) held(null, "maxVis", h.world().getBlockEntity(crucible[0], crucible[1], crucible[2]));
    }

    private static float worth(String thing) {
        int[] of = Workshop.split(thing);
        Object all = ask("thaumcraft.api.RecipesCrucible", "smelting", new Class<?>[0], null);
        return (Float) ask("thaumcraft.api.RecipesCrucible", "getSmeltingResult", new Class<?>[] {ItemStack.class,
            boolean.class, boolean.class}, all, new ItemStack(of[0], 1, of[1]), true, false);
    }

    /** The builder stands over the crucible and lets things fall in, until it holds enough or is nearly full. */
    void feed(float want) {
        if (vis() < 0) {
            throw new IllegalStateException("no crucible stands there");
        }
        if (fuel == null) {
            StringBuilder worths = new StringBuilder();
            for (String each : FUEL) {
                worths.append(' ').append(RecipeBook.name(Workshop.split(each))).append('=').append(worth(each));
                fuel = fuel == null || worth(each) > worth(fuel) ? each : fuel;
            }
            h.note("the crucible holds " + most() + " and gets of" + worths);
        }
        float lacks = want - vis();
        if (lacks <= 0) {
            return;
        }
        int count = Math.min(32, (int) Math.ceil(2.0F * lacks / Math.max(0.1F, worth(fuel))));
        w.have(fuel, Math.max(0, count - w.has(fuel)));
        w.hold(fuel);
        h.stand(Workshop.BUILDER, crucible[0] + 0.5, crucible[1] + 1, crucible[2] + 0.5);
        h.act(Workshop.BUILDER, "aim " + (crucible[0] + 0.5) + " " + crucible[1] + " " + (crucible[2] + 0.5));
        falls = count;
    }

    /** Some ticks later, once the host knows which slot the builder holds. */
    private void drop() {
        for (; falls > 0; falls--) {
            h.act(Workshop.BUILDER, "drop");
            if (falls == 1) {
                h.stand(Workshop.BUILDER, crucible[0] + 0.5, crucible[1], crucible[2] + 2.5);
            }
        }
    }

    /** Lays the parts in the infuser one beside the other, waits for its work and leaves it there. */
    void infuse(int[] at, String makes, int count, int times, String... parts) {
        infuse(at, 2, makes, count, times, parts);
    }

    /** The parts lie from {@code first} on: the infuser has two places for what it makes, the dark one has one. */
    void infuse(int[] at, int first, String makes, int count, int times, String... parts) {
        for (int i = 0; i < parts.length; i++) {
            w.fill(at, first + i, parts[i], times);
        }
        int[] ticks = {0};
        h.until(6000, () -> {
            int tick = ticks[0]++ % EACH;
            if (tick == 0 && w.holds(at, makes) < count) {
                feed(SOME); // an infuser draws half of one a tick, and what is melted too much fills all with taint
            } else if (tick == 3) {
                drop();
            }
            return w.holds(at, makes) >= count;
        }, () -> h.fail("the infuser made " + w.holds(at, makes) + " of " + count + " " + RecipeBook.name(Workshop.split(makes))
                + ", the crucible holds " + vis() + " pure"));
        h.then(() -> {
            if (w.holds(at, makes) >= count) {
                h.ok("infused " + w.holds(at, makes) + " " + RecipeBook.name(Workshop.split(makes)) + " in " + ticks[0] + " ticks");
            }
        });
    }

    void take(int[] at, String thing) {
        h.then(() -> {
            if (w.takes(Workshop.BUILDER, at, thing) == 0) {
                h.fail("the builder took no " + RecipeBook.name(Workshop.split(thing)));
            }
        });
        h.rest(2);
    }

    /** A recipe a discovery gave, laid by clicks: nine cells of the table, null for an empty one. */
    void shape(String makes, String... cells) {
        w.stand(0.5, 0.5);
        h.then(() -> {
            for (String cell : new java.util.HashSet<>(Arrays.asList(cells))) {
                int lacks = cell == null ? 0 : java.util.Collections.frequency(Arrays.asList(cells), cell) - w.has(cell);
                if (lacks > 0 && w.book.isRaw(cell)) { // a full pack was put away meanwhile: what is raw is had anew
                    w.have(cell, lacks);
                } else if (lacks > 0) {
                    w.store.fetch(cell, lacks);
                }
            }
            w.open(Workshop.BUILDER, w.places(At.TABLE).get(0));
            for (int i = 0; i < cells.length; i++) {
                if (cells[i] != null) {
                    w.put(cells[i], 1 + i, 1, 10);
                    w.putBack(10);
                }
            }
            ItemStack out = w.slot(0).getItem();
            if (out == null || !Workshop.key(out).equals(makes)) {
                h.fail("the table makes " + (out == null ? "nothing" : Workshop.key(out)) + " of the recipe for " + makes);
            }
            h.act(Workshop.BUILDER, "click 0 0 true");
            h.act(Workshop.BUILDER, "close");
            if (w.has(makes) > 0) {
                h.ok("made " + RecipeBook.name(Workshop.split(makes)) + " as the discovery tells");
            }
        });
    }

    /**
     * One look at the tables: a theory of what is sought goes under the pen, a discovery to the other player, who reads it.
     * What was used up is laid anew. Enchanted wood among books leads to the trunk; bones among the brains of brainy zombies
     * give fragments of what is forbidden, and these its theories.
     */
    void research(List<int[]> tables, List<Integer> sought) {
        for (int t = 0; t < tables.size(); t++) {
            int[] at = tables.get(t);
            Inventory table = (Inventory) h.world().getBlockEntity(at[0], at[1], at[2]);
            for (int i = FOUND; i < table.getSize(); i++) {
                ItemStack found = table.getItem(i);
                if (found == null) {
                    continue;
                }
                int project = is(found, "itemDiscovery") ? found.getMetadata() : is(found, "itemTheory") ? project(found) : -1;
                boolean wanted = sought.contains(project) && !known().contains(project);
                if (wanted && is(found, "itemDiscovery")) {
                    reads(at, found);
                } else if (wanted && tables.stream().noneMatch(one -> under(one, project)) && !thinks(table, sought)) {
                    swap(at, i);
                    h.note("a theory of " + project + " under the pen");
                } else if (Workshop.key(found).equals(of("itemKnowledgeFragment", 1))) {
                    w.takes(Workshop.BUILDER, at, Workshop.key(found));
                } else if (!wanted) {
                    throwAway(at, i);
                }
            }
            boolean dark = t % 2 == 1;
            String fragment = of("itemKnowledgeFragment", 1);
            lay(at, 0, dark ? w.has(fragment) > 0 ? fragment : "352:0" : of("itemComponents", 4), 4);
            lay(at, 1, dark ? of("itemComponents", 1) : "47:0", 4);
            lay(at, 2, dark ? of("itemComponents", 1) : "47:0", 4);
            lay(at, PAPER, "339:0", 32);
        }
    }

    private boolean thinks(Inventory table, List<Integer> sought) {
        ItemStack stack = table.getItem(0);
        return is(stack, "itemTheory") && sought.contains(project(stack));
    }

    private void lay(int[] at, int index, String thing, int count) {
        if (((Inventory) h.world().getBlockEntity(at[0], at[1], at[2])).getItem(index) != null) {
            return;
        }
        if (w.has(thing) == 0 && w.book.isRaw(thing)) {
            w.have(thing, count);
        }
        int n = Math.min(count, w.has(thing));
        if (n > 0) {
            w.open(Workshop.BUILDER, at);
            w.put(thing, w.shown(at, index), n, w.own(Workshop.BUILDER));
            w.putBack(w.own(Workshop.BUILDER));
            h.act(Workshop.BUILDER, "close");
        }
    }

    private void throwAway(int[] at, int index) {
        w.open(Workshop.BUILDER, at);
        h.act(Workshop.BUILDER, "click " + w.shown(at, index) + " 0 false");
        h.act(Workshop.BUILDER, "click -999 0 false");
        h.act(Workshop.BUILDER, "close");
    }

    private static boolean is(ItemStack stack, String field) {
        return stack != null && of(field, 0).startsWith(stack.id + ":");
    }

    private static int project(ItemStack theory) {
        return (Integer) ask("thaumcraft.arcana.research.ItemTheory", "getProject", new Class<?>[] {int.class}, null,
                theory.getMetadata());
    }

    boolean under(int[] at, int project) {
        ItemStack stack = ((Inventory) h.world().getBlockEntity(at[0], at[1], at[2])).getItem(0);
        return is(stack, "itemTheory") && project(stack) == project;
    }

    private void swap(int[] at, int from) {
        w.open(Workshop.BUILDER, at);
        h.act(Workshop.BUILDER, "click " + w.shown(at, from) + " 0 false");
        h.act(Workshop.BUILDER, "click " + w.shown(at, 0) + " 0 false");
        w.putBack(w.own(Workshop.BUILDER));
        w.same("a theory laid under the pen");
        h.act(Workshop.BUILDER, "close");
    }

    private void reads(int[] at, ItemStack found) {
        String thing = Workshop.key(found);
        if (w.takes(Workshop.OTHER, at, thing) == 0) {
            h.fail("the other player took no discovery out of the table");
            return;
        }
        if (inHand(Workshop.OTHER, thing)) {
            h.act(Workshop.OTHER, "useitem");
        }
    }

    /** Takes the thing in that guest's hand, out of its pack by clicks when it lies there. */
    boolean inHand(int guest, String thing) {
        ItemStack[] items = h.player(guest).inventory.items;
        for (int i = 0; i < 36; i++) {
            if (items[i] == null || !Workshop.key(items[i]).equals(thing)) {
                continue;
            }
            int hand = i;
            if (i >= 9) {
                hand = 7;
                h.act(guest, "own");
                h.act(guest, "declare");
                h.act(guest, "click " + i + " 0 false");
                h.act(guest, "click " + (36 + hand) + " 0 false");
                h.act(guest, "click " + i + " 0 false");
                h.act(guest, "close");
            }
            h.act(guest, "select " + hand);
            return true;
        }
        h.fail("guest " + guest + " has no " + RecipeBook.name(Workshop.split(thing)) + ": " + Arrays.toString(items));
        return false;
    }

    /** Digs a full crucible and the conduit beside it and sets them anew: the taint in them goes into the air. */
    void renew(int[] conduit) {
        for (int[] at : new int[][] {conduit, crucible}) {
            String[] thing = new String[1];
            h.then(() -> {
                thing[0] = h.world().getBlock(at[0], at[1], at[2]) + ":" + h.world().getBlockMetadata(at[0], at[1], at[2]);
                w.room();
                w.hold(tool());
            });
            h.rest(3);
            w.dig(at[0], at[1], at[2], 600);
            h.rest(12);
            h.then(() -> h.stand(Workshop.BUILDER, at[0] + 0.5, at[1], at[2] + 0.5));
            h.rest(20);
            h.then(() -> h.stand(Workshop.BUILDER, at[0] + 0.5, at[1], at[2] + 2.5));
            h.rest(3);
            h.then(() -> w.set(thing[0], at[0], at[1], at[2]));
            h.rest(5);
        }
        h.then(() -> h.ok("the crucible is dug and set anew, it holds " + vis()));
    }

    /** The builder's iron pick, worn or not. */
    String tool() {
        for (ItemStack stack : h.player(Workshop.BUILDER).inventory.items) {
            if (stack != null && stack.id == 257) {
                return Workshop.key(stack);
            }
        }
        return "257:0";
    }
}
