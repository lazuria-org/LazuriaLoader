package lazuria.mods.stationapi.compat.blocks;

import java.lang.reflect.Field;
import java.util.Map;

/**
 * The item of a block a classic mod put on another block's number. A classic mod replaces a block by making a
 * new one on its number (BetaTweaks' tall grass and dead bush on 31 and 32); the game's item of that number
 * places whatever block holds the number, so the new block keeps the old one's item. StationAPI finds a block's
 * item in a map it fills as each block item is registered ({@code StationFlatteningItem.BLOCK_ITEMS}), where the new block has
 * no entry: its item is then none, and StationAPI's own lookups of it (a mod's item colour for the game's tall
 * grass) fail. Once ModLoader's mods have made their blocks, each block without an entry gets the block item
 * of its number. Read through reflection: the loader does not link against StationAPI.
 */
public final class ClassicBlockItems {
    private static final String BLOCK = "net.minecraft.unmapped.C_81592558";
    private static final String ITEM = "net.minecraft.unmapped.C_98888256";
    private static final String BLOCK_ITEM = "net.minecraft.unmapped.C_71827890";
    private static final String BLOCKS = "f_44428008";
    private static final String ITEMS = "f_38445253";
    private static final String FLATTENING_ITEM = "net.modificationstation.stationapi.api.item.StationFlatteningItem";

    private ClassicBlockItems() {
    }

    /** Links each block without an item in StationAPI's map to its number's block item; returns how many. */
    @SuppressWarnings("unchecked")
    public static int link(ClassLoader loader) throws ReflectiveOperationException {
        Class<?> block = Class.forName(BLOCK, false, loader);
        Class<?> item = Class.forName(ITEM, false, loader);
        Class<?> blockItem = Class.forName(BLOCK_ITEM, false, loader);
        Object[] blocks = (Object[]) block.getField(BLOCKS).get(null);
        Object[] items = (Object[]) item.getField(ITEMS).get(null);
        Field field = Class.forName(FLATTENING_ITEM, false, loader).getField("BLOCK_ITEMS");
        Map<Object, Object> map = (Map<Object, Object>) field.get(null);
        int linked = 0;
        for (int id = 1; id < Math.min(blocks.length, items.length); id++) {
            if (blocks[id] != null && blockItem.isInstance(items[id]) && !map.containsKey(blocks[id])) {
                map.put(blocks[id], items[id]);
                linked++;
            }
        }
        return linked;
    }
}
