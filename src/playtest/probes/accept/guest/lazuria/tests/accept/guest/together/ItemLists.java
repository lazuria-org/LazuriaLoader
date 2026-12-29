package lazuria.tests.accept.guest.together;

import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import lazuria.core.KeptOut;
import net.minecraft.block.Block;
import net.minecraft.crafting.CraftingManager;
import net.minecraft.crafting.recipe.Recipe;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/**
 * What a client's item list shows against what its 1.2.5 mods give: each kind of theirs that their own lists for a
 * creative player name, or that a recipe makes, and whether How Many Items shows it, under the name the mod gives it.
 */
final class ItemLists {
    private static final String ERA = "lazuria.mods.bridge125.api.era.";
    private final Map<String, String> shown = new TreeMap<>();
    private final Map<String, String> given = new TreeMap<>();

    private ItemLists() {
    }

    /** Writes both to the file, a line each, and answers how many there are and what is missing or has no name. */
    static String of(String file) {
        try {
            ItemLists lists = new ItemLists();
            lists.shown();
            lists.creative();
            lists.made();
            return lists.told(file);
        } catch (IOException | ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
    }

    private String told(String file) throws IOException {
        List<String> lines = new ArrayList<>();
        List<String> wrong = new ArrayList<>();
        given.forEach((kind, name) -> {
            String as = shown.get(kind);
            String line = kind + "\t" + name + "\t" + (as == null ? "MISSING" : as);
            lines.add(line);
            boolean nameless = name.contains("||"); // Forestry's propolis pipe has no name in 1.2.5 either
            if (as == null || !nameless && !name.contains("|" + as.trim() + "|")) {
                wrong.add(line.replace(' ', '_').replace('\t', ';'));
            }
        });
        shown.forEach((kind, name) -> lines.add("shown\t" + kind + "\t" + name));
        Files.write(Paths.get(file), lines, StandardCharsets.UTF_8);
        return shown.size() + " " + given.size() + " " + wrong.size() + " " + String.join(" ", wrong.subList(0, Math.min(12, wrong.size())));
    }

    private void shown() throws ReflectiveOperationException {
        Method name = Class.forName("hmi.Utils").getMethod("getNiceItemName", ItemStack.class, boolean.class);
        for (Object each : (List<?>) Class.forName("hmi.Utils").getMethod("itemList").invoke(null)) {
            shown.put(kind((ItemStack) each), String.valueOf(name.invoke(null, each, false)));
        }
    }

    private void creative() throws ReflectiveOperationException {
        Method block = Class.forName(ERA + "Creative").getMethod("block", Block.class, ArrayList.class);
        Method item = Class.forName(ERA + "Creative").getMethod("item", Item.class, ArrayList.class);
        for (Item each : Item.BY_ID) {
            if (each == null || !era125(each)) {
                continue;
            }
            ArrayList<Object> list = new ArrayList<>();
            if (each instanceof BlockItem && each.id < Block.BY_ID.length) {
                block.invoke(null, Block.BY_ID[each.id], list);
            } else {
                item.invoke(null, each, list);
            }
            list.forEach(stack -> give((ItemStack) stack, "creative"));
        }
    }

    /** What the crafting table, the furnace and Thaumcraft's infusers and crucible make. */
    private void made() throws ReflectiveOperationException {
        for (Object recipe : CraftingManager.getInstance().getRecipes()) {
            give(((Recipe) recipe).getResult(), "crafted");
        }
        for (Object out : net.minecraft.crafting.SmeltingManager.getInstance().getRecipes().values()) {
            give(out instanceof ItemStack ? (ItemStack) out : null, "smelted");
        }
        try {
            Object infusing = Kept.type("thaumcraft.api.RecipesInfuser").getMethod("infusing").invoke(null);
            for (Object out : (List<?>) infusing.getClass().getField("resultList").get(infusing)) {
                give(out instanceof ItemStack ? (ItemStack) out : null, "infused");
            }
        } catch (ClassNotFoundException none) {
            return; // a play without the mod
        }
    }

    private void give(ItemStack stack, String how) {
        if (stack == null || stack.getItem() == null || !era125(stack.getItem()) || KeptOut.contains(stack.id)
                || stack.getMetadata() < 0 || stack.isDamageable() && stack.getMetadata() > 0) {
            return;
        }
        try {
            Object name = Class.forName(ERA + "Tooltips").getMethod("displayName", Item.class, ItemStack.class)
                    .invoke(null, stack.getItem(), stack);
            String before = given.getOrDefault(kind(stack), stack.getItem().getClass().getName() + "|" + ("" + name).trim() + "|");
            given.put(kind(stack), before.contains(how) ? before : before + how + ",");
        } catch (InvocationTargetException refused) {
            given.put(kind(stack), stack.getItem().getClass().getName() + "| refuses its name: " + refused.getCause());
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
    }

    private static boolean era125(Item item) {
        try {
            return (Boolean) Class.forName(ERA + "ItemProbes").getMethod("isEra125", Item.class).invoke(null, item);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
    }

    private static String kind(ItemStack stack) {
        return String.format("%05d:%d", stack.id, stack.getMetadata());
    }
}
