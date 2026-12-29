package lazuria.mods.bridge125.api.era;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import lazuria.core.KeptOut;
import net.minecraft.block.Block;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/**
 * Forge 1.2.5's {@code addCreativeItems}. Beta has no creative inventory, so the game never asks for
 * these lists; a mod that asks itself reaches the block's or item's own override when its class
 * has one, else Forge's default.
 */
public final class Creative {
    private Creative() {
    }

    /**
     * Every kind the 1.2.5 mods show a creative player, for a list that shows all items: blocks and items by number, but
     * what is kept out of the game. A mod whose list fails has none here.
     */
    public static List<ItemStack> kinds() {
        List<ItemStack> kinds = new ArrayList<>();
        for (Item item : Item.BY_ID) {
            if (item == null || !ItemProbes.isEra125(item) || KeptOut.contains(item.id)) {
                continue;
            }
            ArrayList<Object> list = new ArrayList<>();
            try {
                if (item instanceof BlockItem && item.id < Block.BY_ID.length && Block.BY_ID[item.id] != null) {
                    block(Block.BY_ID[item.id], list);
                } else {
                    item(item, list);
                }
            } catch (RuntimeException broken) {
                System.err.println("1.2.5 bridge: the creative list of " + item.getClass().getName() + " fails: " + broken);
            }
            for (Object stack : list) {
                if (stack instanceof ItemStack && ((ItemStack) stack).getItem() != null && !KeptOut.contains(((ItemStack) stack).id)) {
                    ((ItemStack) stack).size = 1;
                    kinds.add((ItemStack) stack);
                }
            }
        }
        return kinds;
    }

    /** A block adds nothing by default. */
    public static void block(Block block, ArrayList<Object> list) {
        override(block, list);
    }

    /** An item adds one stack of itself (Forge's two exceptions are 1.2.5 items Beta lacks). */
    public static void item(Item item, ArrayList<Object> list) {
        if (!override(item, list)) {
            list.add(new ItemStack(item, 1));
        }
    }

    /** {@code super.addCreativeItems} from a mod's block: Forge's default, nothing. */
    public static void blockSuper(Block block, ArrayList<Object> list) {
    }

    /** {@code super.addCreativeItems} from a mod's item: Forge's default. */
    public static void itemSuper(Item item, ArrayList<Object> list) {
        list.add(new ItemStack(item, 1));
    }

    /** Runs the receiver class's own {@code addCreativeItems}, if a mod class declares one. */
    private static boolean override(Object receiver, ArrayList<Object> list) {
        try {
            Method method = receiver.getClass().getMethod("addCreativeItems", ArrayList.class);
            method.invoke(receiver, list);
            return true;
        } catch (NoSuchMethodException none) {
            return false;
        } catch (IllegalAccessException | InvocationTargetException error) {
            throw new IllegalStateException("1.2.5 bridge: addCreativeItems of " + receiver, error);
        }
    }
}
