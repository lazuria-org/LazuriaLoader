package lazuria.mods.wideids;

import java.lang.reflect.Array;
import lazuria.hooks.b173.Access;

/**
 * Block ids above 255 in the two places that count or carry a block by one byte outside the chunks: the break event
 * (2001: the sound and particles of a broken block), whose number holds the id and the metadata, and a map's tally
 * of the blocks under a pixel. {@link WideTransforms} puts these calls in the game's classes.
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

    private static Object colour(Object blocks, int id) {
        Object block = Array.get(blocks, id);
        return block == null ? null : Access.material_map_color(Access.block_material(block));
    }
}
