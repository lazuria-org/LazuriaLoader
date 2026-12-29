package lazuria.tests.accept.guest.together.evening;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lazuria.tests.accept.guest.together.evening.RecipeBook.At;
import lazuria.tests.accept.guest.together.evening.RecipeBook.Way;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/**
 * A guest makes things out of raw ones by clicks: at a crafting table, in furnaces, in the machines it has built. What a
 * thing takes is made first, down to the raw ones, which are handed over just before they are used. A thing that cannot be
 * made, or that its table does not make, fails by its name.
 */
public final class Workshop extends Clicks {
    /** The most of a thing laid on a table at once. */
    private static final int AT_ONCE = 16;
    /** With fewer free places than this the pack is cleared before the next work. */
    private static final int ROOM = 10;
    /** Beta's own numbers: its last block, then its items but the records. */
    private static final int LAST_BLOCK = 96;
    private static final int BLOCKS = 255;
    private static final int LAST_ITEM = 359;
    /** Eight for one coal. */
    private static final int PER_COAL = 8;
    private final Map<At, List<int[]>> places = new HashMap<>();
    /** What the builder will have once all that is planned is done. */
    private final Map<String, Integer> planned = new LinkedHashMap<>();
    /** What the plan takes of what is there. */
    private final Map<String, Integer> used = new LinkedHashMap<>();
    int made;

    /** One step: a way taken some times, or, without one, a raw thing had. */
    private static final class Step {
        private final Way way;
        private final int times;
        private final List<int[]> cells;
        private final String thing;

        private Step(Way way, int times, List<int[]> cells, String thing) {
            this.way = way;
            this.times = times;
            this.cells = cells;
            this.thing = thing;
        }
    }

    public Workshop(Hands h, RecipeBook book) {
        super(h, book);
    }

    /** A place to make things at, from now on. */
    void place(At at, int x, int y, int z) {
        places.computeIfAbsent(at, k -> new ArrayList<>()).add(new int[] {x, y, z});
        h.then(() -> book.has(at));
    }

    /** The number and damage of the thing the mods call so; of several the one that can be made. */
    static String called(RecipeBook book, String name) {
        String out = null;
        for (int id = 1; id < Item.BY_ID.length; id++) {
            for (int meta = 0; Item.BY_ID[id] != null && meta < (Item.BY_ID[id].hasCustomData() ? 16 : 1); meta++) {
                String key = id + ":" + meta;
                try {
                    if (name.equals(Item.BY_ID[id].getTranslationKey(new ItemStack(id, 1, meta)))
                            && (out == null || !book.can(out) && book.can(key))) {
                        out = key;
                    }
                } catch (RuntimeException none) {
                    break;
                }
            }
        }
        if (out == null) {
            throw new IllegalStateException("the pack has no " + name);
        }
        return out;
    }

    /** Whether the pack has a thing, or a class, of that name. */
    boolean there(String name) {
        try {
            called(book, name);
            return true;
        } catch (IllegalStateException none) {
            for (String full : new String[] {name, "net.minecraft.src." + name, "era125." + name}) {
                try {
                    Class.forName(full, false, Workshop.class.getClassLoader());
                    return true;
                } catch (ClassNotFoundException | LinkageError absent) {
                    // not under this name
                }
            }
            return name.matches("[0-9]+:[0-9]+");
        }
    }

    String called(String name) {
        return called(book, name);
    }

    /**
     * Before the next leg the builder is rid of what lies about: raw things and Beta's own that no wear tells apart, which
     * are had or made again at need. What the mods' legs made is kept in a {@link Store}, for the host's restart. After
     * fourteen legs the pack was full and nothing more could be had.
     */
    void putAway() {
        h.act(BUILDER, "close");
        ItemStack[] items = h.player(BUILDER).inventory.items;
        for (int i = 0; i < items.length; i++) {
            if (items[i] != null && (book.isRaw(key(items[i])) || (items[i].id <= LAST_BLOCK || items[i].id > BLOCKS
                    && items[i].id <= LAST_ITEM) && !items[i].getItem().isDamageable())) {
                h.give(BUILDER, i, null);
            } else if (items[i] != null) {
                store.keep(i);
            }
        }
    }

    /** Out of the store, what is there of each. */
    void bring(String[] names) {
        for (String name : names) {
            String thing = thing(name);
            store.fetch(thing, store.kept().getOrDefault(thing, 0));
            h.note("out of the store: " + has(thing) + " " + RecipeBook.name(split(thing)));
        }
    }

    @Override
    void room() {
        int free = 0;
        for (ItemStack stack : h.player(BUILDER).inventory.items) {
            free += stack == null ? 1 : 0;
        }
        if (free < ROOM) {
            putAway();
        }
    }

    /** Makes the thing, and what it is made of, and has it in the builder's inventory. */
    void make(String name, int count) {
        stand(0.5, 0.5);
        h.then(() -> {
            String thing = thing(name);
            room();
            List<Step> steps = new ArrayList<>();
            planned.clear();
            used.clear();
            for (ItemStack stack : h.player(BUILDER).inventory.items) {
                if (stack != null) {
                    planned.merge(key(stack), stack.size, Integer::sum);
                }
            }
            Map<String, Integer> carried = new HashMap<>(planned);
            store.kept().forEach((each, n) -> planned.merge(each, n, Integer::sum));
            try {
                plan(thing, count, steps, 0);
            } catch (IllegalStateException cannot) {
                h.fail("make " + RecipeBook.name(split(thing)) + ": " + cannot.getMessage());
                return;
            }
            used.forEach((each, n) -> store.fetch(each, n - carried.getOrDefault(each, 0)));
            for (Step step : steps) {
                step(step);
            }
            h.then(() -> {
                int have = has(thing);
                if (have < count) {
                    h.fail("make " + count + " " + RecipeBook.name(split(thing)) + ": the builder has " + have);
                } else {
                    made++;
                    h.ok("made " + count + " " + RecipeBook.name(split(thing)) + " in " + steps.stream().filter(s -> s.way != null)
                            .count() + " steps");
                }
            });
            h.rest(2); // an EE2 thing takes its look in its first tick
            h.then(() -> same("having made " + name));
        });
    }

    private void plan(String thing, int count, List<Step> steps, int depth) {
        int need = count - planned.getOrDefault(thing, 0);
        int there = Math.min(count, planned.getOrDefault(thing, 0));
        planned.merge(thing, -there, Integer::sum);
        used.merge(thing, there, Integer::sum);
        if (need <= 0) {
            return;
        }
        if (book.isRaw(thing)) {
            steps.add(new Step(null, need, null, thing));
            return;
        }
        Way way = book.way(thing);
        if (way == null || depth > 30) {
            throw new IllegalStateException((depth == 0 ? "" : RecipeBook.name(split(thing)) + " ") + book.why(thing));
        }
        int times = (need + way.result[2] - 1) / way.result[2];
        List<int[]> cells = new ArrayList<>();
        Map<String, Integer> all = new LinkedHashMap<>();
        for (List<int[]> cell : way.cells) {
            int[] in = cell.isEmpty() ? null : book.chosen(cell);
            cells.add(in);
            if (in != null) {
                all.merge(RecipeBook.key(in), in[2] * times, Integer::sum);
            }
        }
        all.forEach((in, n) -> plan(in, n, steps, depth + 1));
        steps.add(new Step(way, times, cells, thing));
        planned.merge(thing, times * way.result[2] - need, Integer::sum);
    }

    private void step(Step step) {
        if (step.way == null) {
            h.then(() -> have(step.thing, step.times));
        } else if (step.way.at == At.TABLE || step.way.at == At.ROLLING) {
            int most = AT_ONCE;
            for (int[] cell : step.cells) {
                most = cell == null ? most : Math.max(1, Math.min(most, Item.BY_ID[cell[0]].getMaxStackSize() / cell[2]));
            }
            for (int left = step.times; left > 0; left -= most) {
                int times = Math.min(left, most);
                h.then(() -> craft(step, times));
                h.rest(1);
            }
        } else {
            new Ovens(this).run(step.way.at, places.get(step.way.at), step.cells, step.thing, step.times, step.way.result[2]);
        }
    }

    private void craft(Step step, int times) {
        int[] table = places.get(step.way.at).get(0);
        open(BUILDER, table);
        for (String in : new java.util.LinkedHashSet<>(keys(step.cells))) {
            for (int i = 0; i < step.cells.size(); i++) {
                if (step.cells.get(i) == null || !RecipeBook.key(step.cells.get(i)).equals(in)) {
                    continue;
                }
                int slot = 1 + (step.way.width == 0 ? i : i / step.way.width * 3 + i % step.way.width);
                put(in, slot, times * step.cells.get(i)[2], 10);
            }
            putBack(10);
        }
        ItemStack makes = slot(0).getItem();
        if (makes == null || !key(makes).equals(step.thing)) {
            h.fail("the " + step.way.at + " makes " + (makes == null ? "nothing" : RecipeBook.name(new int[] {makes.id,
                    makes.getMetadata()})) + " of the recipe for " + RecipeBook.name(split(step.thing)));
        }
        for (int i = 0; i < times; i++) { // Beta's shift click makes one at a time
            h.act(BUILDER, "click 0 0 true");
        }
        for (int cell = 1; cell <= 9; cell++) { // a tool the recipe leaves in the grid falls out as it closes: it is taken out first
            if (slot(cell).getItem() != null) {
                h.act(BUILDER, "click " + cell + " 0 true");
            }
        }
        h.act(BUILDER, "close");
    }

    private static List<String> keys(List<int[]> cells) {
        List<String> out = new ArrayList<>();
        for (int[] cell : cells) {
            if (cell != null) {
                out.add(RecipeBook.key(cell));
            }
        }
        return out;
    }

    List<int[]> places(At at) {
        return places.get(at);
    }

    /** One of a thing, as a cell of a recipe has it. */
    static int[] split1(String thing) {
        int[] of = split(thing);
        return new int[] {of[0], of[1], 1};
    }

    /** Coal for so many things. */
    static int coal(int things) {
        return (things + PER_COAL - 1) / PER_COAL;
    }
}
