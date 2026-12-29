package lazuria.mods.bridge125.api;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import lazuria.mods.bridge125.api.era.Vanilla;
import net.minecraft.crafting.recipe.Recipe;
import net.minecraft.item.ItemStack;

/**
 * 1.2.5 mods' crafting recipes made of what Beta has ({@code BetaContent};
 * docs/reference/bridge-125.md, "Beta's own content"). A recipe asks for iron bars or an ender pearl, which a Beta
 * world does not give and which would bring 1.2.5's ways into it: each such ingredient becomes a Beta item, and a recipe
 * that makes one of 1.2.5's own items is taken out, so that a player never holds one.
 */
public final class BetaIngredients {
    /** 1.2.5's name of the item, a metadata when it is that one alone, and Beta's number in its place. */
    private static final Object[][] SWAPS = {
        {"item.blazeRod", null, 289}, {"item.blazePowder", null, 289}, {"item.ghastTear", null, 289}, // gunpowder
        {"item.enderPearl", null, 264}, // a diamond
        {"item.goldNugget", null, 266}, {"tile.fenceIron", null, 265}, {"item.cauldron", null, 42},
        {"tile.thinGlass", null, 20}, {"item.glassBottle", null, 20}, {"tile.fenceGate", null, 85}, {"tile.netherFence", null, 85},
        {"tile.stonebricksmooth", 1, 48}, {"tile.stonebricksmooth", null, 24}, {"tile.netherBrick", null, 45},
        {"tile.redstoneLight", null, 89}, {"item.magmaCream", null, 341}, {"item.speckledMelon", null, 322},
        {"item.spiderEye", null, 287}, {"item.fermentedSpiderEye", null, 287}, {"tile.vine", null, 18},
        {"tile.waterlily", null, 81}, {"item.rottenFlesh", null, 352}, {"tile.enchantmentTable", null, 47},
    };
    /**
     * What works on 1.2.5's own things alone, though it is made of Beta's: Forestry's mushroom farm and its harvester
     * grow huge mushrooms, Thaumcraft's charm of souls eats the experience a foe drops. A recipe that asks for an item not named here (nether wart, a melon, a potion) goes too: a
     * Beta item in its place would make a machine that has nothing to do.
     */
    private static final java.util.Set<String> IDLE = new java.util.HashSet<>(java.util.Arrays.asList(
            "tile.planter.5", "tile.harvester.6", "item.tcicharmsouls"));

    private BetaIngredients() {
    }

    /** Whether the item, made of Beta's things, has nothing to do in Beta. */
    static boolean idle(ItemStack made) {
        return IDLE.contains(made.getTranslationKey());
    }

    /** Once every mod has added its recipes: those of one table, with the numbers of 1.2.5's own items. */
    static void swap(List<?> table, java.util.Set<Integer> own, String of) {
        Map<Integer, Object[][]> swaps = swaps(own);
        int swapped = 0;
        int removed = 0;
        for (Iterator<?> recipes = table.iterator(); recipes.hasNext();) {
            Object recipe = recipes.next();
            ItemStack made = recipe instanceof Recipe ? ((Recipe) recipe).getResult() : null;
            boolean out = made != null && (swaps.containsKey(made.id) || idle(made));
            if (made != null && made.getMetadata() > BetaContent.known(made.id)) {
                made.setDamage(0); // planks of 1.2.5's fourth kind of wood, which stack with no others
            }
            int used = out ? -1 : swap(recipe, swaps);
            if (used < 0) {
                recipes.remove();
                removed++;
            } else {
                swapped += used;
            }
        }
        ModLoader.getLogger().info("1.2.5 bridge: " + of + ": " + swapped + " recipes take Beta's ingredients, " + removed
                + " that make or need 1.2.5's own items are out");
    }

    /** What stands for each of 1.2.5's own numbers. */
    private static Map<Integer, Object[][]> swaps(java.util.Set<Integer> own) {
        Map<Integer, Object[][]> swaps = new HashMap<>();
        for (Object[] swap : SWAPS) {
            int id = Vanilla.number((String) swap[0]);
            if (id > 0 && own.contains(id)) {
                Object[][] old = swaps.getOrDefault(id, new Object[0][]);
                Object[][] all = java.util.Arrays.copyOf(old, old.length + 1);
                all[old.length] = swap;
                swaps.put(id, all);
            }
        }
        for (int id : own) {
            swaps.putIfAbsent(id, new Object[0][]);
        }
        return swaps;
    }

    /**
     * What stands for a stack, an item or a block of 1.2.5's own, in a table of a mod's that is no recipe yet; the same
     * when it is none, null when nothing stands for it. Arrays within are changed in place.
     */
    static Object standIn(Object asked, java.util.Set<Integer> own) {
        Map<Integer, Object[][]> swaps = swaps(own);
        if (asked instanceof Object[]) {
            Object[] all = (Object[]) asked;
            for (int i = 0; i < all.length; i++) {
                Object other = standIn(all[i], own);
                all[i] = other == null ? all[i] : other;
            }
        } else if (asked instanceof ItemStack && own.contains(((ItemStack) asked).id)) {
            return beta((ItemStack) asked, swaps.get(((ItemStack) asked).id));
        } else if (asked instanceof net.minecraft.item.Item && own.contains(((net.minecraft.item.Item) asked).id)) {
            ItemStack beta = beta(new ItemStack((net.minecraft.item.Item) asked), swaps.get(((net.minecraft.item.Item) asked).id));
            return beta == null ? null : beta.getItem();
        } else if (asked instanceof net.minecraft.block.Block && own.contains(((net.minecraft.block.Block) asked).id)) {
            ItemStack beta = beta(new ItemStack((net.minecraft.block.Block) asked), swaps.get(((net.minecraft.block.Block) asked).id));
            return beta == null ? null : beta.getItem();
        }
        return asked;
    }

    /** 1 when an ingredient was swapped, 0 when none was, -1 when one has nothing in its place. */
    private static int swap(Object recipe, Map<Integer, Object[][]> swaps) {
        int used = 0;
        for (Class<?> type = recipe.getClass(); type != null && type != Object.class; type = type.getSuperclass()) {
            for (Field field : type.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers()) || field.getType().isPrimitive()) {
                    continue;
                }
                Object cells;
                try {
                    field.setAccessible(true);
                    cells = field.get(recipe);
                } catch (IllegalAccessException | RuntimeException closed) {
                    continue;
                }
                int count = cells instanceof Object[] ? ((Object[]) cells).length : cells instanceof List ? ((List<?>) cells).size() : 0;
                for (int i = 0; i < count; i++) {
                    Object cell = cells instanceof Object[] ? ((Object[]) cells)[i] : ((List<?>) cells).get(i);
                    if (cell instanceof ItemStack && swaps.containsKey(((ItemStack) cell).id)) {
                        ItemStack beta = beta((ItemStack) cell, swaps.get(((ItemStack) cell).id));
                        if (beta == null) {
                            return -1;
                        }
                        put(cells, i, beta);
                        used = 1;
                    }
                }
            }
        }
        return used;
    }

    private static ItemStack beta(ItemStack era, Object[][] swaps) {
        for (Object[] swap : swaps) {
            if (swap[1] == null || (Integer) swap[1] == era.getMetadata()) {
                return new ItemStack((Integer) swap[2], era.size, 0);
            }
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    private static void put(Object cells, int at, ItemStack stack) {
        if (cells instanceof Object[]) {
            ((Object[]) cells)[at] = stack;
        } else {
            ((List<Object>) cells).set(at, stack);
        }
    }
}
