package lazuria.mods.bridge125.api;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import lazuria.mods.bridge125.api.era.Vanilla;
import net.minecraft.crafting.CraftingManager;
import net.minecraft.crafting.recipe.Recipe;
import net.minecraft.item.ItemStack;

/**
 * 1.2.5 mods' crafting recipes made of what Beta has ({@code bridge125.beta-ingredients}, on unless set off;
 * docs/reference/bridge-125.md, "Beta's own ingredients"). A recipe asks for iron bars or an ender pearl, which a Beta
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
        {"tile.redstoneLight", null, 89}, {"item.magmaCream", null, 341}, {"item.netherStalkSeeds", null, 40},
        {"tile.melon", null, 86}, {"item.melon", null, 86}, {"item.speckledMelon", null, 322},
        {"item.spiderEye", null, 287}, {"item.fermentedSpiderEye", null, 287}, {"tile.mycel", null, 3}, {"tile.vine", null, 18},
        {"tile.waterlily", null, 81},
    };
    /** What no Beta item stands for: a recipe that asks for it goes. */
    private static final String[] NONE = {"item.potion"};

    private BetaIngredients() {
    }

    /** Once every mod has added its recipes. */
    public static void swap() {
        Map<Integer, Object[][]> swaps = new HashMap<>();
        for (Object[] swap : SWAPS) {
            int id = Vanilla.number((String) swap[0]);
            if (id > 0) {
                Object[][] old = swaps.getOrDefault(id, new Object[0][]);
                Object[][] all = java.util.Arrays.copyOf(old, old.length + 1);
                all[old.length] = swap;
                swaps.put(id, all);
            }
        }
        for (String name : NONE) {
            int id = Vanilla.number(name);
            if (id > 0) {
                swaps.put(id, new Object[0][]);
            }
        }
        int swapped = 0;
        int removed = 0;
        for (Iterator<?> recipes = CraftingManager.getInstance().getRecipes().iterator(); recipes.hasNext();) {
            Object recipe = recipes.next();
            ItemStack made = recipe instanceof Recipe ? ((Recipe) recipe).getResult() : null;
            int used = made != null && swaps.containsKey(made.id) ? -1 : swap(recipe, swaps);
            if (used < 0) {
                recipes.remove();
                removed++;
            } else {
                swapped += used;
            }
        }
        ModLoader.getLogger().info("1.2.5 bridge: " + swapped + " recipes take Beta's ingredients, " + removed
                + " that make or need 1.2.5's own items are out");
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
