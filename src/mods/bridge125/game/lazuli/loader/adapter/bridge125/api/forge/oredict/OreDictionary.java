package lazuli.loader.adapter.bridge125.api.forge.oredict;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import lazuli.loader.adapter.bridge125.api.forge.IOreHandler;
import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/**
 * Forge 1.2.5's ore dictionary: names ({@code "ingotCopper"}) numbered in first-use order, each with
 * the stacks registered under it. Handlers hear of each registration, the earlier ones included.
 */
public class OreDictionary {
    private static int nextId;
    private static final HashMap<String, Integer> IDS = new HashMap<>();
    private static final HashMap<Integer, ArrayList<ItemStack>> STACKS = new HashMap<>();
    private static final ArrayList<IOreHandler> HANDLERS = new ArrayList<>();

    /** The name's number, given in first-use order. */
    public static int getOreID(String name) {
        Integer id = IDS.get(name);
        if (id == null) {
            id = nextId++;
            IDS.put(name, id);
            STACKS.put(id, new ArrayList<ItemStack>());
        }
        return id;
    }

    public static String getOreName(int id) {
        for (Map.Entry<String, Integer> entry : IDS.entrySet()) {
            if (entry.getValue() == id) {
                return entry.getKey();
            }
        }
        return "Unknown";
    }

    public static ArrayList<ItemStack> getOres(String name) {
        return getOres(getOreID(name));
    }

    /** The live list of the number's stacks (an empty one is kept for an unknown number). */
    public static ArrayList<ItemStack> getOres(Integer id) {
        ArrayList<ItemStack> stacks = STACKS.get(id);
        if (stacks == null) {
            stacks = new ArrayList<>();
            STACKS.put(id, stacks);
        }
        return stacks;
    }

    /** Adds a handler and replays every registration so far to it. */
    @SuppressWarnings("unchecked")
    public static void registerOreHandler(IOreHandler handler) {
        HANDLERS.add(handler);
        for (Map.Entry<String, Integer> entry : ((HashMap<String, Integer>) IDS.clone()).entrySet()) {
            for (ItemStack stack : getOres(entry.getValue())) {
                handler.registerOre(entry.getKey(), stack);
            }
        }
    }

    public static void registerOre(String name, Item item) {
        registerOre(name, new ItemStack(item));
    }

    public static void registerOre(String name, Block block) {
        registerOre(name, new ItemStack(block));
    }

    public static void registerOre(String name, ItemStack stack) {
        registerOre(name, getOreID(name), stack);
    }

    public static void registerOre(int id, Item item) {
        registerOre(id, new ItemStack(item));
    }

    public static void registerOre(int id, Block block) {
        registerOre(id, new ItemStack(block));
    }

    public static void registerOre(int id, ItemStack stack) {
        registerOre(getOreName(id), id, stack);
    }

    private static void registerOre(String name, int id, ItemStack stack) {
        ItemStack copy = stack.copy();
        getOres(id).add(copy);
        for (IOreHandler handler : HANDLERS) {
            handler.registerOre(name, copy);
        }
    }
}
