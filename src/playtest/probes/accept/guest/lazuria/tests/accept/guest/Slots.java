package lazuria.tests.accept.guest;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.block.Block;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;

/**
 * Whether each block's number is its own item's, asked once every mod is loaded: a block that took the number of
 * another mod's item, or an item that took a block's, leaves the block with no item, and what should give it gives the
 * other thing.
 */
public final class Slots {
    private Slots() {
    }

    /** {@code <number> <block> has the item <item>} for each block whose number is an item that places no such block. */
    public static List<String> wrong() {
        List<String> out = new ArrayList<>();
        for (int number = 1; number < Math.min(Block.BY_ID.length, Item.BY_ID.length); number++) {
            Block block = Block.BY_ID[number];
            Item item = Item.BY_ID[number];
            if (block != null && item != null && !(item instanceof BlockItem && placed(item) == number)) {
                out.add(number + " " + block.getClass().getName() + " (" + block.getTranslationKey() + ") has the item "
                        + item.getClass().getName() + " (" + item.getTranslationKey() + ")");
            }
        }
        return out;
    }

    /** The number of the block the item places, which the game keeps to itself. */
    private static int placed(Item item) {
        try {
            return (Integer) Class.forName("lazuria.hooks.b173.Access", true, Thread.currentThread().getContextClassLoader())
                    .getMethod("block_item_block", Object.class).invoke(null, item);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
    }
}
