package lazuria.tests.accept.guest.together.evening;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.crafting.CraftingManager;
import net.minecraft.crafting.SmeltingManager;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/**
 * How the running game makes each thing out of raw ones: the recipes of its crafting tables and furnaces, and of the
 * machines a player has by then, as the mods and the beta-only setting left them. Things are written {@code id:damage}.
 */
public final class RecipeBook {
    /** Where a thing is made. */
    enum At { TABLE, FURNACE, MACERATOR, ALLOY_FURNACE, ROLLING }

    /** One way to make a thing: what may lie in each cell (none in an empty one), and the grid's width, 0 for any order. */
    static final class Way {
        final At at;
        final List<List<int[]>> cells;
        final int width;
        final int[] result;

        Way(At at, List<List<int[]>> cells, int width, int[] result) {
            this.at = at;
            this.cells = cells;
            this.width = width;
            this.result = result;
        }
    }

    private final Map<String, List<Way>> ways = new HashMap<>();
    private final Map<String, Double> cost = new HashMap<>();
    private final Map<String, Way> best = new HashMap<>();
    private final Map<Integer, String> cheapest = new HashMap<>();
    private final Map<String, Integer> raw = new LinkedHashMap<>();
    private final EnumSet<At> has = EnumSet.of(At.TABLE, At.FURNACE);
    private int unread;

    RecipeBook() {
        crafted(CraftingManager.getInstance().getRecipes(), At.TABLE);
        crafted(rolled(), At.ROLLING);
        for (int id = 1; id < Item.BY_ID.length; id++) {
            for (int meta = 0; Item.BY_ID[id] != null && meta < (Item.BY_ID[id].hasCustomData() ? 16 : 1); meta++) {
                ItemStack out = smelted(new ItemStack(id, 1, meta));
                if (out != null) {
                    add(new Way(At.FURNACE, one(new int[] {id, meta, 1}), 1, triple(out)));
                }
            }
        }
        for (Object entry : list("ic2.common.TileEntityMacerator", "recipes")) {
            Map.Entry<?, ?> recipe = (Map.Entry<?, ?>) entry;
            add(new Way(At.MACERATOR, one(triple((ItemStack) recipe.getKey())), 1, triple((ItemStack) recipe.getValue())));
        }
        table("ic2.TileEntityMacerator", "recipes").forEach((in, out) -> add(new Way(At.MACERATOR, one(new int[] {(Integer) in, -1, 1}),
                1, triple((ItemStack) out))));
        for (Object entry : list("eloraam.core.CraftLib", "alloyRecipes")) {
            List<?> recipe = (List<?>) entry;
            List<List<int[]>> cells = new ArrayList<>();
            for (ItemStack in : (ItemStack[]) recipe.get(0)) {
                cells.add(Collections.singletonList(triple(in)));
            }
            add(new Way(At.ALLOY_FURNACE, cells, 0, triple((ItemStack) recipe.get(1))));
        }
    }

    /** Beta's IC2 has its machines' recipes by the number of what goes in. */
    private static Map<?, ?> table(String type, String field) {
        try {
            Field held = Class.forName(type).getDeclaredField(field);
            held.setAccessible(true);
            return (Map<?, ?>) held.get(null);
        } catch (ReflectiveOperationException absent) {
            return Collections.emptyMap();
        }
    }

    private void crafted(List<?> recipes, At at) {
        for (Object recipe : recipes) {
            ItemStack out;
            try {
                out = ((net.minecraft.crafting.recipe.Recipe) recipe).getResult();
            } catch (RuntimeException none) {
                out = null; // one that makes what lies in it anew
            }
            List<List<int[]>> cells = out == null ? null : cells(recipe);
            if (cells == null) {
                unread++;
                continue;
            }
            add(new Way(at, cells, width(recipe, cells.size()), triple(out)));
        }
    }

    private static List<?> rolled() {
        for (String name : new String[] {"", "era125."}) {
            try {
                Class<?> rolling = Class.forName(name + "railcraft.common.util.crafting.RollingMachineCraftingManager");
                return (List<?>) rolling.getMethod("getRecipeList").invoke(rolling.getMethod("getInstance").invoke(null));
            } catch (ReflectiveOperationException | LinkageError absent) {
                // not under this name
            }
        }
        return Collections.emptyList();
    }

    private static List<List<int[]>> one(int[] in) {
        return Collections.singletonList(Collections.singletonList(in));
    }

    private void add(Way way) {
        ways.computeIfAbsent(key(way.result), k -> new ArrayList<>()).add(way);
    }

    int size() {
        return ways.size();
    }

    int unread() {
        return unread;
    }

    /** A raw thing, had at will; {@code worth} tells how gladly it is used. */
    void raw(String thing, int worth) {
        raw.put(thing, worth);
    }

    boolean isRaw(String thing) {
        return raw.containsKey(thing);
    }

    /** From now on that place is there. */
    void has(At place) {
        has.add(place);
        reckon();
    }

    /** Finds the cheapest way to each thing that can be made at all. */
    void reckon() {
        cost.clear();
        best.clear();
        cheapest.clear();
        raw.forEach((thing, worth) -> cost(thing, worth));
        for (boolean more = true; more;) {
            more = false;
            for (List<Way> of : ways.values()) {
                for (Way way : of) {
                    double sum = has.contains(way.at) ? way.at == At.TABLE || way.at == At.ROLLING ? 0.5 : 3.0 : Double.MAX_VALUE;
                    for (List<int[]> cell : way.cells) {
                        int[] in = cell.isEmpty() || sum == Double.MAX_VALUE ? null : chosen(cell);
                        sum = cell.isEmpty() ? sum : in == null ? Double.MAX_VALUE : sum + cost.get(key(in)) * in[2];
                    }
                    String made = key(way.result);
                    if (sum < Double.MAX_VALUE && !raw.containsKey(made)
                            && sum / way.result[2] < cost.getOrDefault(made, Double.MAX_VALUE) - 1e-9) {
                        cost(made, sum / way.result[2]);
                        best.put(made, way);
                        more = true;
                    }
                }
            }
        }
    }

    private void cost(String thing, double worth) {
        cost.put(thing, worth);
        int id = Integer.parseInt(thing.substring(0, thing.indexOf(':')));
        String now = cheapest.get(id);
        if (now == null || cost.get(now) >= worth) {
            cheapest.put(id, thing);
        }
    }

    /** Of what may lie in a cell the cheapest there is, with its damage; null when none can be had. */
    int[] chosen(List<int[]> cell) {
        int[] out = null;
        for (int[] each : cell) {
            String thing = each[1] < 0 || each[1] > 32000 ? cheapest.get(each[0]) : key(each);
            if (thing != null && cost.containsKey(thing) && (out == null || cost.get(thing) < cost.get(key(out)))) {
                out = new int[] {each[0], Integer.parseInt(thing.substring(thing.indexOf(':') + 1)), Math.max(1, each[2])};
            }
        }
        return out;
    }

    /** What that place makes of one thing, or null. */
    Way of(At at, String thing) {
        int[] in = Workshop.split(thing);
        for (List<Way> each : ways.values()) {
            for (Way way : each) {
                if (way.at == at && way.cells.size() == 1 && way.cells.get(0).stream().anyMatch(may -> may[0] == in[0]
                        && (may[1] < 0 || may[1] > 32000 || may[1] == in[1]))) {
                    return way;
                }
            }
        }
        return null;
    }

    boolean can(String thing) {
        return cost.containsKey(thing);
    }

    Way way(String thing) {
        return best.get(thing);
    }

    /** Why a thing cannot be made: of each of its recipes the first part that cannot be had. */
    String why(String thing) {
        List<String> out = new ArrayList<>();
        for (Way way : ways.getOrDefault(thing, Collections.emptyList())) {
            for (List<int[]> cell : way.cells) {
                if (!cell.isEmpty() && chosen(cell) == null) {
                    String part = (has.contains(way.at) ? "" : way.at + " ") + name(cell.get(0));
                    if (!out.contains(part)) {
                        out.add(part);
                    }
                    break;
                }
            }
        }
        return ways.containsKey(thing) ? "wants " + out : "no recipe makes it";
    }

    static String name(int[] thing) {
        Item item = Item.BY_ID[thing[0]];
        String called = item == null ? "nothing" : String.valueOf(item.getTranslationKey(new ItemStack(thing[0], 1, Math.max(0, thing[1]))));
        return key(thing) + " " + called;
    }

    static String key(int[] thing) {
        return thing[0] + ":" + thing[1];
    }

    private static int[] triple(ItemStack stack) {
        // a tool's damage is its wear, or its charge in Beta's IC2: no thing of its own
        return new int[] {stack.id, stack.isDamageable() ? 0 : stack.getMetadata(), Math.max(1, stack.size)};
    }

    /** What a furnace makes of a stack, by its damage too as the 1.2.5 bridge's furnaces do. */
    private static ItemStack smelted(ItemStack stack) {
        try {
            return (ItemStack) Class.forName("lazuria.mods.bridge125.api.era.Smelting").getMethod("result",
                    SmeltingManager.class, ItemStack.class).invoke(null, SmeltingManager.getInstance(), stack);
        } catch (ReflectiveOperationException | LinkageError none) {
            return SmeltingManager.getInstance().getResult(stack.id);
        }
    }

    private static List<?> list(String type, String field) {
        for (String name : new String[] {type, "era125." + type}) {
            try {
                Field held = Class.forName(name).getDeclaredField(field);
                held.setAccessible(true);
                return (List<?>) held.get(null);
            } catch (ReflectiveOperationException absent) {
                // not under this name
            }
        }
        return Collections.emptyList();
    }

    /** What may lie in each cell, by the first field that holds stacks, their lists or ore names; null without one. */
    private static List<List<int[]>> cells(Object recipe) {
        for (Class<?> type = recipe.getClass(); type != null && type != Object.class; type = type.getSuperclass()) {
            for (Field field : type.getDeclaredFields()) {
                Object held;
                try {
                    field.setAccessible(true);
                    held = Modifier.isStatic(field.getModifiers()) ? null : field.get(recipe);
                } catch (IllegalAccessException | RuntimeException unread) {
                    continue;
                }
                List<?> in = held instanceof Object[] ? Arrays.asList((Object[]) held) : held instanceof List ? (List<?>) held : null;
                List<List<int[]>> out = in == null || in.isEmpty() || in.size() > 9 ? null : new ArrayList<>();
                boolean any = false;
                for (Object cell : out == null ? Collections.emptyList() : in) {
                    List<int[]> may = may(cell);
                    if (may == null) {
                        out = null;
                        break;
                    }
                    any |= cell != null;
                    out.add(may);
                }
                if (out != null && any) {
                    return out;
                }
            }
        }
        return null;
    }

    private static List<int[]> may(Object cell) {
        List<int[]> out = new ArrayList<>();
        List<?> of = cell == null ? Collections.emptyList() : cell instanceof ItemStack ? Collections.singletonList(cell)
                : cell instanceof List ? (List<?>) cell : cell instanceof String ? ores((String) cell) : null;
        if (of == null) {
            return null;
        }
        for (Object each : of) {
            if (each instanceof ItemStack) {
                out.add(triple((ItemStack) each));
            }
        }
        return cell != null && out.isEmpty() ? Collections.singletonList(new int[] {0, 0, 1}) : out;
    }

    private static List<?> ores(String name) {
        try {
            return (List<?>) Class.forName("lazuria.mods.bridge125.api.forge.oredict.OreDictionary").getMethod("getOres",
                    String.class).invoke(null, name);
        } catch (ReflectiveOperationException | LinkageError none) {
            return Collections.emptyList();
        }
    }

    /** Cells in a row: the recipe's first number from 1 to 3 that divides them; 0 for one of any order. */
    private static int width(Object recipe, int cells) {
        for (Class<?> type = recipe.getClass(); type != null && type != Object.class; type = type.getSuperclass()) {
            for (Field field : type.getDeclaredFields()) {
                try {
                    field.setAccessible(true);
                    int n = field.getType() == int.class && !Modifier.isStatic(field.getModifiers()) ? field.getInt(recipe) : 0;
                    if (n >= 1 && n <= 3 && cells % n == 0) {
                        return n;
                    }
                } catch (IllegalAccessException | RuntimeException unread) {
                    // no width
                }
            }
        }
        return 0;
    }
}
