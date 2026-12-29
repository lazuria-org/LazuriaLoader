package lazuria.mods.bridge125.api;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import lazuria.mods.bridge125.api.era.CodeSources;
import lazuria.mods.bridge125.api.era.Smelting;
import lazuria.mods.bridge125.api.era.Vanilla;
import net.minecraft.crafting.CraftingManager;
import net.minecraft.crafting.SmeltingManager;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

/**
 * Keeps the blocks and items of 1.2.5's own game out of a Beta world ({@code bridge125.beta-only}, on unless set off;
 * docs/reference/bridge-125.md, "Beta's own content"). The mods need them to load, and would hand them out: a crusher's
 * gold nuggets, a crop of melons, vines on a tree. Recipes that name one are taken out of the mods' machines, plants
 * that give one are not bred, and one that is set in the world becomes a Beta block. What a mod's code hands out by
 * itself is changed as it is translated ({@code BetaStandIns}).
 */
public final class BetaContent {
    /** The classes that hold the mods' machine recipes, in static collections or in their one instance. */
    static final String[] MACHINES = {
        "ic2.common.TileEntityMacerator", "ic2.common.TileEntityExtractor", "ic2.common.TileEntityCompressor",
        "railcraft.common.util.crafting.RockCrusherCraftingManager",
        "railcraft.common.util.crafting.CokeOvenCraftingManager",
        "railcraft.common.util.crafting.BlastFurnaceCraftingManager", "eloraam.core.CraftLib",
        "forestry.factory.MachineMoistener$RecipeManager", "forestry.factory.MachineSqueezer$RecipeManager",
        "forestry.factory.MachineFermenter$RecipeManager", "forestry.factory.MachineFabricator$RecipeManager",
        "forestry.factory.MachineCentrifuge$RecipeManager", "forestry.factory.MachineCarpenter$RecipeManager",
        "forestry.factory.MachineBottler$RecipeManager", "thaumcraft.api.RecipesInfuser",
    };
    /** Blocks both games have, and the highest metadata of a stack that Beta knows. */
    private static final int[][] KINDS = {{5, 0}, {6, 2}, {17, 2}, {18, 2}, {24, 0}, {44, 3}};
    private static final Random RANDOM = new Random();
    /** The numbers of 1.2.5's own blocks and items, once the mods are loaded; null while none is kept out. */
    private static Set<Integer> own;

    private BetaContent() {
    }

    /** Once every mod has added its recipes. */
    public static void closeOff() {
        Set<Integer> found = Vanilla.standing();
        BetaIngredients.swap(CraftingManager.getInstance().getRecipes(), found, "crafting");
        Class<?> rolling = type("railcraft.common.util.crafting.RollingMachineCraftingManager");
        Object rolled = rolling == null ? null : read(rolling, "instance", null);
        if (rolled != null) {
            BetaIngredients.swap((List<?>) read(rolling, "recipes", rolled), found, "rolling machine");
        }
        @SuppressWarnings("unchecked")
        List<Object> crafting = (List<Object>) CraftingManager.getInstance().getRecipes();
        DrawnRecipes.order(crafting);
        own = found;
        int out = purge(SmeltingManager.getInstance().getRecipes());
        out += Smelting.removeIf(BetaContent::era);
        for (String name : MACHINES) {
            Class<?> type = type(name);
            for (Field field : type == null ? new Field[0] : type.getDeclaredFields()) {
                Object value = Modifier.isStatic(field.getModifiers()) ? read(type, field.getName(), null) : null;
                if (value != null && value.getClass() == type) {
                    out += purgeHeld(type, value);
                } else {
                    out += purge(value);
                }
            }
        }
        crops();
        worth();
        research();
        lazuria.core.KeptOut.set(found);
        ModLoader.getLogger().info("1.2.5 bridge: " + out + " machine recipes that name 1.2.5's own items are out");
    }

    /** Whether the number is of one of 1.2.5's own. */
    static boolean owns(int number) {
        return own != null && own.contains(number);
    }

    /** Whether the stack is one of 1.2.5's own, or a kind of a block that Beta does not know (jungle wood). */
    static boolean era(ItemStack stack) {
        return own != null && (own.contains(stack.id) || stack.getMetadata() > known(stack.id));
    }

    /** The highest metadata Beta knows of the block; of any other thing, all. */
    static int known(int id) {
        for (int[] kind : KINDS) {
            if (kind[0] == id) {
                return kind[1];
            }
        }
        return Integer.MAX_VALUE;
    }

    /**
     * Each second, where the world's authority is: what a player carries of 1.2.5's own is taken away. Nothing gives
     * one, so this finds none; a way not known here would show in the log, and gain the player nothing.
     */
    static void takeAway(World world) {
        if (own == null || world.isMultiplayer || world.getTime() % 20 != 0) {
            return;
        }
        for (Object o : world.players) {
            net.minecraft.entity.mob.player.PlayerEntity player = (net.minecraft.entity.mob.player.PlayerEntity) o;
            for (ItemStack[] part : new ItemStack[][] {player.inventory.items, player.inventory.armor}) {
                for (int i = 0; i < part.length; i++) {
                    if (part[i] != null && own.contains(part[i].id)) {
                        ModLoader.getLogger().warning("1.2.5 bridge: " + player.name + " carried " + part[i].getTranslationKey()
                                + ", which is not of Beta: taken away. Please report what gave it");
                        part[i] = null;
                    }
                }
            }
        }
    }

    /** What an IC2 crop gives ({@code BetaStandIns}): nine nuggets are an ingot, so one time in nine it gives that. */
    public static ItemStack crop(ItemStack given) {
        if (given == null || !era(given)) {
            return given;
        } else if (given.id == Vanilla.number("item.goldNugget")) {
            return RANDOM.nextInt(9) == 0 ? new ItemStack(266, given.size, 0) : null;
        }
        return given.id == Vanilla.number("item.seeds_pumpkin") ? new ItemStack(86, 1, 0) : null;
    }

    /** IC2's melons and nether wart are not bred, and a pumpkin is the seed of the pumpkin's crop. */
    private static void crops() {
        Class<?> cards = type("ic2.api.CropCard");
        if (cards == null) {
            return;
        }
        Object[] crops = (Object[]) read(cards, "cropCardList", null);
        for (int i = 0; i < crops.length; i++) {
            String name = crops[i] == null ? "" : crops[i].getClass().getSimpleName();
            if (name.equals("CropMelon") || name.equals("CropNetherWart")) {
                crops[i] = null;
            }
        }
        @SuppressWarnings("unchecked")
        Map<Object, Object> seeds = (Map<Object, Object>) read(cards, "baseseeds", null);
        Object pumpkin = null;
        for (Iterator<Map.Entry<Object, Object>> all = seeds.entrySet().iterator(); all.hasNext();) {
            Map.Entry<Object, Object> seed = all.next();
            if (era((ItemStack) seed.getKey())) {
                pumpkin = ((ItemStack) seed.getKey()).id == Vanilla.number("item.seeds_pumpkin") ? seed.getValue() : pumpkin;
                all.remove();
            }
        }
        if (pumpkin != null) {
            seeds.put(new ItemStack(86, 1, 0), pumpkin);
        }
    }

    /**
     * Thaumcraft makes a recipe when its research is done, out of what the research holds: its ingredients are Beta's from
     * the start. An item that is studied leads to researches of its own; those of 1.2.5's items are led to by what
     * stands for them, so that each can still be found. One that makes what has nothing to do in Beta asks for itself to be
     * known first, so that nobody comes upon it: a project is known by its place in the list, which stays.
     */
    @SuppressWarnings("unchecked")
    private static void research() {
        Class<?> api = type("thaumcraft.api.ThaumCraftApi");
        if (api == null) {
            return;
        }
        for (String table : new String[] {"researchProjects", "researchProjectAddons"}) {
            for (Object project : (List<?>) read(api, table, null)) {
                for (Object part : (List<?>) project) {
                    Object[] teaches = part instanceof Object[] ? (Object[]) part : new Object[0];
                    for (int i = 1; i < teaches.length; i++) { // the first is what it makes, for which nothing stands
                        Object beta = BetaIngredients.standIn(teaches[i], own);
                        teaches[i] = beta == null ? teaches[i] : beta;
                    }
                }
            }
        }
        List<?> projects = (List<?>) read(api, "researchProjects", null);
        for (int i = 0; i < projects.size(); i++) {
            Object[] teaches = (Object[]) ((List<?>) projects.get(i)).get(3);
            if (teaches[0] instanceof ItemStack && (era((ItemStack) teaches[0]) || BetaIngredients.idle((ItemStack) teaches[0]))) {
                ((Map<Object, Object>) read(api, "researchRequisites", null)).put(i, new int[] {i});
            }
        }
        Map<Object, Object> studied = (Map<Object, Object>) read(api, "researchItems", null);
        for (Object key : studied.keySet().toArray()) {
            int id = (Integer) ((List<?>) key).get(0);
            if (!own.contains(id)) {
                continue;
            }
            List<?> leads = (List<?>) studied.remove(key);
            Object beta = BetaIngredients.standIn(new ItemStack(id, 1, 0), own);
            if (beta == null) {
                continue;
            }
            List<?> to = Arrays.asList(((ItemStack) beta).id, ((ItemStack) beta).getMetadata());
            List<?> known = (List<?>) studied.get(to);
            int[] all = java.util.stream.IntStream.concat(ints(leads), known == null ? java.util.stream.IntStream.empty()
                    : ints(known)).distinct().toArray();
            List<?> of = known == null ? leads : known;
            studied.put(to, Arrays.asList(of.get(0), of.get(1), all));
        }
    }

    private static java.util.stream.IntStream ints(List<?> studied) {
        return studied.get(2) == null ? java.util.stream.IntStream.empty() : Arrays.stream((int[]) studied.get(2));
    }

    /** Equivalent Exchange turns anything into what has a worth: 1.2.5's own items have none. */
    private static void worth() {
        Class<?> maps = type("ee.EEMaps");
        Map<?, ?> values = maps == null ? new HashMap<>() : (Map<?, ?>) read(maps, "alchemicalValues", null);
        for (Iterator<? extends Map.Entry<?, ?>> all = values.entrySet().iterator(); all.hasNext();) {
            Map.Entry<?, ?> value = all.next();
            int id = (Integer) value.getKey();
            if (own.contains(id)) {
                all.remove();
            } else if (value.getValue() instanceof Map) {
                ((Map<?, ?>) value.getValue()).keySet().removeIf(kind -> (Integer) kind > known(id));
            }
        }
    }

    /** The recipes one instance holds: in lists side by side (Thaumcraft's infusions), a recipe goes from all of them. */
    private static int purgeHeld(Class<?> type, Object holder) {
        List<Object> held = new java.util.ArrayList<>();
        List<List<?>> columns = new java.util.ArrayList<>();
        for (Field field : type.getDeclaredFields()) {
            Object value = Modifier.isStatic(field.getModifiers()) ? null : read(type, field.getName(), holder);
            held.add(value);
            if (value instanceof List) {
                columns.add((List<?>) value);
            }
        }
        if (lazuria.core.TableRows.aligned(columns)) {
            held.removeAll(columns);
            return lazuria.core.TableRows.removeIf(columns, cell -> names(cell, 0))
                    + held.stream().mapToInt(BetaContent::purge).sum();
        }
        return held.stream().mapToInt(BetaContent::purge).sum();
    }

    /** Takes out of a collection what names one of 1.2.5's own items, and answers how many. */
    private static int purge(Object recipes) {
        int before = 0;
        if (recipes instanceof Map) {
            before = ((Map<?, ?>) recipes).size();
            ((Map<?, ?>) recipes).entrySet().removeIf(entry -> own.contains(entry.getKey()) || names(entry, 0));
            return before - ((Map<?, ?>) recipes).size();
        } else if (recipes instanceof Collection) {
            before = ((Collection<?>) recipes).size();
            ((Collection<?>) recipes).removeIf(recipe -> names(recipe, 0));
            return before - ((Collection<?>) recipes).size();
        }
        return 0;
    }

    /** Whether it names one; a crusher's recipe loses only that result, unless it has no other. */
    private static boolean names(Object o, int depth) {
        if (o == null || depth > 4) {
            return false;
        } else if (o instanceof ItemStack) {
            return era((ItemStack) o);
        } else if (o instanceof Map.Entry) {
            return names(((Map.Entry<?, ?>) o).getKey(), depth + 1) || names(((Map.Entry<?, ?>) o).getValue(), depth + 1);
        } else if (o instanceof Collection) {
            return ((Collection<?>) o).stream().anyMatch(one -> names(one, depth + 1));
        } else if (o instanceof Object[]) {
            return Arrays.stream((Object[]) o).anyMatch(one -> names(one, depth + 1));
        } else if (o instanceof Map) {
            Map<?, ?> results = (Map<?, ?>) o;
            return purge(results) > 0 && results.isEmpty();
        } else if (!CodeSources.translated(o.getClass())) {
            return false;
        }
        for (Class<?> type = o.getClass(); type != null && type != Object.class; type = type.getSuperclass()) {
            for (Field field : type.getDeclaredFields()) {
                if (!Modifier.isStatic(field.getModifiers()) && !field.getType().isPrimitive()
                        && names(read(type, field.getName(), o), depth + 1)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** A mod's class by its own name, or null when the pack has none. */
    static Class<?> type(String name) {
        for (String at : new String[] {name, "era125." + name}) {
            try {
                return Class.forName(at, true, BetaContent.class.getClassLoader());
            } catch (ClassNotFoundException absent) {
                // not under this name
            }
        }
        return null;
    }

    static Object read(Class<?> type, String name, Object of) {
        try {
            Field field = type.getDeclaredField(name);
            field.setAccessible(true);
            return field.get(of);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("1.2.5 bridge: " + type.getName() + "." + name, error);
        }
    }
}
