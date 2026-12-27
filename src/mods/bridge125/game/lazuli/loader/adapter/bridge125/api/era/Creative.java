package lazuli.loader.adapter.bridge125.api.era;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import net.minecraft.block.Block;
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
