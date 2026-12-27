package lazuria.mods.wideids;

import java.lang.reflect.Array;
import lazuria.hooks.b173.Access;

/**
 * Block ids above 255 in the two places that count or carry a block by one byte outside the chunks: the break event
 * (2001: the sound and particles of a broken block), whose number holds the id and the metadata, and a map's tally
 * of the blocks under a pixel. And where the game takes an item for a block by its number, under 256: to draw it as a
 * block, and to burn wood in a furnace. {@link NumberTransforms} puts these calls in the game's classes.
 */
public final class WideNumbers {
    /** Set in a break event's number that holds a wide id: 16 bits of id, then the metadata. */
    private static final int WIDE = 1 << 30;
    private static final int[] LIKE = new int[WideStorage.CAPACITY];

    private WideNumbers() {
    }

    /** The break event's number: the game's own ({@code id + metadata * 256}) for the ids it has room for. */
    public static int broken(int id, int metadata) {
        return id < 256 ? id + metadata * 256 : WIDE | (metadata & 15) << 16 | id;
    }

    public static int brokenBlock(int number) {
        return (number & WIDE) == 0 ? number & 255 : number & 0xFFFF;
    }

    public static int brokenMetadata(int number) {
        return (number & WIDE) == 0 ? number >> 8 & 255 : number >> 16 & 15;
    }

    /** The block a map counts for {@code id}: itself, or for a wide id the first block of the same map colour. */
    public static int onMap(int id) {
        if (id < 256) {
            return id;
        }
        if (LIKE[id] == 0) {
            Object blocks = Access.block_table(null);
            Object colour = colour(blocks, id);
            int like = 1;
            for (int other = 1; other < 256; other++) {
                if (colour != null && colour(blocks, other) == colour) {
                    like = other;
                    break;
                }
            }
            LIKE[id] = like;
        }
        return LIKE[id];
    }

    /** Whether each wide number is a block's own item: 0 not asked yet, 1 it is, 2 it is not. */
    private static final byte[] BLOCK_ITEMS = new byte[WideStorage.CAPACITY];

    /** Whether the item of that number is a block's: the game's own test, or for a wide number its block's own item. */
    public static boolean ofBlock(int item) {
        if (item < 256 || item >= WideStorage.CAPACITY) {
            return item < 256;
        }
        if (BLOCK_ITEMS[item] == 0) {
            Object blocks = Access.block_table(null);
            boolean own = item < Array.getLength(blocks) && Array.get(blocks, item) != null && item == places(item);
            BLOCK_ITEMS[item] = (byte) (own ? 1 : 2);
        }
        return BLOCK_ITEMS[item] == 1;
    }

    /** The block the item places, -1 when it is no block item. */
    private static int places(int item) {
        try {
            return (Integer) Access.block_item_block(Array.get(Access.item_table(null), item));
        } catch (RuntimeException other) {
            return -1;
        }
    }

    private static Object colour(Object blocks, int id) {
        Object block = Array.get(blocks, id);
        return block == null ? null : Access.material_map_color(Access.block_material(block));
    }
}
