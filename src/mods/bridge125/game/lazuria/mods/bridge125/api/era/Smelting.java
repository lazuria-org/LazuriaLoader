package lazuria.mods.bridge125.api.era;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.block.entity.FurnaceBlockEntity;
import net.minecraft.crafting.SmeltingManager;
import net.minecraft.item.ItemStack;

/**
 * Forge 1.2.5's smelting recipes by metadata ({@code FurnaceRecipes.addSmelting(id, metadata, result)})
 * beside Beta's by item id, and Forge's {@code getSmeltingResult(stack)}, which asks them first. Beta's
 * furnace asks {@link #cooking} with the stack it cooks ({@code FurnaceSites}).
 */
public final class Smelting {
    private static final Map<List<Integer>, ItemStack> BY_METADATA = new HashMap<>();

    private Smelting() {
    }

    /**
     * Forge's {@code addSmelting(id, metadata, result)}. With StationAPI and ModLoader installed the recipe
     * plan keeps it too, with its owner (docs/resolver/recipes.md, "Recipes"); alone nothing listens.
     */
    public static synchronized void add(SmeltingManager manager, int id, int metadata, ItemStack result) {
        BY_METADATA.put(Arrays.asList(id, metadata), result);
        if (lazuria.core.Hooks.booted()) {
            lazuria.core.Hooks.fire("recipes.smelting-metadata", id, metadata, result);
        }
    }

    public static void addSuper(SmeltingManager manager, int id, int metadata, ItemStack result) {
        add(manager, id, metadata, result);
    }

    /** The game's table by id knows nothing of these recipes. The plan holds a second copy of each. */
    public static synchronized int removeIf(Predicate<ItemStack> out) {
        int before = BY_METADATA.size();
        BY_METADATA.entrySet().removeIf(entry -> {
            int id = entry.getKey().get(0);
            int metadata = entry.getKey().get(1);
            if (!out.test(new ItemStack(id, 1, metadata)) && !out.test(entry.getValue())) {
                return false;
            }
            if (lazuria.core.Hooks.booted()) {
                lazuria.core.Hooks.fire("recipes.smelting-metadata", id, metadata, null);
            }
            return true;
        });
        return before - BY_METADATA.size();
    }

    /** Each recipe by metadata, what goes in and what comes out, for a list that shows them ({@code FurnaceShown}). */
    public static synchronized List<ItemStack[]> byMetadata() {
        List<ItemStack[]> out = new java.util.ArrayList<>();
        BY_METADATA.forEach((in, result) -> out.add(new ItemStack[] {new ItemStack(in.get(0), 1, in.get(1)), result.copy()}));
        return out;
    }

    /**
     * Forge's {@code getSmeltingResult(stack)}: the recipe of the stack's id and metadata, else of its id; the
     * recipe plan's choice when it answers (with StationAPI and ModLoader installed).
     */
    public static synchronized ItemStack result(SmeltingManager manager, ItemStack stack) {
        if (stack == null) {
            return null;
        }
        Object planned = lazuria.core.Hooks.booted()
                ? lazuria.core.Hooks.fire("recipes.smelting-result", stack).result() : null;
        if (planned instanceof Object[]) {
            return (ItemStack) ((Object[]) planned)[0];
        }
        ItemStack own = BY_METADATA.get(Arrays.asList(stack.id, stack.getMetadata()));
        return own != null ? own : manager.getResult(stack.id);
    }

    public static ItemStack resultSuper(SmeltingManager manager, ItemStack stack) {
        return result(manager, stack);
    }

    /** Beta's furnace reads the result of the item {@code id} it cooks: Forge's answer for its input stack. */
    public static ItemStack cooking(SmeltingManager manager, int id, FurnaceBlockEntity furnace) {
        ItemStack input = furnace.getItem(0);
        return input != null && input.id == id ? result(manager, input) : manager.getResult(id);
    }

    /** The furnace's slot at a side, as Forge 1.2.5 gives it: the fuel below, the input above, else the result. */
    public static int slotAt(int side) {
        return side == 0 ? 1 : side == 1 ? 0 : 2;
    }
}
