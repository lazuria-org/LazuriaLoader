package lazuli.loader.tool.worldkit;

import java.nio.ByteBuffer;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * StationAPI's flattened chunk ({@code stationapi:sections} in a chunk's {@code Level}): each 16-high section keeps
 * its blocks as a palette of block state names and their indices packed in a long array (NBT tag 12), and its
 * metadata as nibbles. Read into Beta's chunk arrays (block id low and high byte, metadata) as StationAPI's own
 * conversion back to McRegion reads them: Beta's blocks and items by StationAPI's names for them
 * ({@code minecraft:grass_block}, {@code minecraft:coal}), any other block or item a mod numbers without a name of its
 * own by its number ({@code modloader:block_4094}, {@code modloader:item_5277}). A name of neither kind (a StationAPI
 * mod's own block) reads as {@link #UNNAMED}.
 */
final class Flattened {
    static final String SECTIONS = "stationapi:sections";
    /** The number a block or item reads as when its name has none here. */
    static final int UNNAMED = 0xffff;
    /** Beta's blocks 0 to 96 by StationAPI's names, in number order. */
    private static final String BLOCKS =
            "air stone grass_block dirt cobblestone oak_planks sapling bedrock flowing_water water flowing_lava "
            + "lava sand gravel gold_ore iron_ore coal_ore log leaves sponge glass lapis_ore lapis_block dispenser "
            + "sandstone note_block red_bed powered_rail detector_rail sticky_piston cobweb grass dead_bush piston "
            + "piston_head wool moving_piston dandelion rose brown_mushroom red_mushroom gold_block iron_block "
            + "double_slab slab bricks tnt bookshelf mossy_cobblestone obsidian torch fire spawner oak_stairs "
            + "chest redstone_wire diamond_ore diamond_block crafting_table wheat farmland furnace furnace_lit "
            + "oak_sign oak_door ladder rail cobblestone_stairs oak_wall_sign lever oak_pressure_plate iron_door "
            + "stone_pressure_plate redstone_ore redstone_ore_lit redstone_torch redstone_torch_lit stone_button "
            + "snow ice snow_block cactus clay sugar_cane jukebox oak_fence carved_pumpkin netherrack soul_sand "
            + "glowstone nether_portal jack_o_lantern cake repeater repeater_lit locked_chest oak_trapdoor ";
    /** Beta's items 256 to 359 by StationAPI's names, in number order (and the records 2256, 2257). */
    private static final String ITEMS =
            "iron_shovel iron_pickaxe iron_axe flint_and_steel apple bow arrow coal diamond iron_ingot "
            + "gold_ingot iron_sword wooden_sword wooden_shovel wooden_pickaxe wooden_axe stone_sword stone_shovel "
            + "stone_pickaxe stone_axe diamond_sword diamond_shovel diamond_pickaxe diamond_axe stick bowl "
            + "mushroom_stew golden_sword golden_shovel golden_pickaxe golden_axe string feather gunpowder "
            + "wooden_hoe stone_hoe iron_hoe diamond_hoe golden_hoe wheat_seeds wheat bread leather_helmet "
            + "leather_chestplate leather_leggings leather_boots chainmail_helmet chainmail_chestplate "
            + "chainmail_leggings chainmail_boots iron_helmet iron_chestplate iron_leggings iron_boots "
            + "diamond_helmet diamond_chestplate diamond_leggings diamond_boots golden_helmet golden_chestplate "
            + "golden_leggings golden_boots flint porkchop cooked_porkchop painting golden_apple oak_sign oak_door "
            + "bucket water_bucket lava_bucket minecart saddle iron_door redstone snowball oak_boat leather "
            + "milk_bucket brick clay_ball sugar_cane paper book slime_ball chest_minecart furnace_minecart egg "
            + "compass fishing_rod clock glowstone_dust cod cooked_cod dye bone sugar cake red_bed repeater cookie "
            + "map shears ";
    private static final Map<String, Integer> BLOCK_IDS = table(BLOCKS, 0);
    private static final Map<String, Integer> ITEM_IDS = table(ITEMS + "music_disc_13 music_disc_cat", 256);

    private Flattened() {
    }

    private static Map<String, Integer> table(String names, int first) {
        Map<String, Integer> out = new HashMap<>();
        String[] all = names.trim().split(" ");
        for (int i = 0; i < all.length; i++) {
            out.put("minecraft:" + all[i], first + i < 360 ? first + i : 2256 + first + i - 360);
        }
        return out;
    }

    /** A block's number by its name. */
    static int block(String name) {
        Integer id = BLOCK_IDS.get(name);
        return id != null ? id : numbered(name, "modloader:block_");
    }

    /** An item's number by its name: an item's own name first, then a block's (a block in a stack). */
    static int item(String name) {
        Integer id = ITEM_IDS.get(name);
        return id != null ? id : BLOCK_IDS.containsKey(name) ? BLOCK_IDS.get(name) : numbered(name, "modloader:item_");
    }

    private static int numbered(String name, String prefix) {
        String tail = name.startsWith(prefix) ? name.substring(prefix.length()) : "";
        return !tail.isEmpty() && tail.chars().allMatch(Character::isDigit) ? Integer.parseInt(tail) : UNNAMED;
    }

    /**
     * The sections into Beta's arrays ({@code low} and {@code upper}: the block id's bytes, {@code data}: the
     * metadata nibbles; Beta's order, {@code x << 11 | z << 7 | y}).
     */
    @SuppressWarnings("unchecked")
    static void read(List<Object> sections, byte[] low, byte[] upper, byte[] data) {
        for (Object raw : sections) {
            Map<String, Object> section = (Map<String, Object>) raw;
            int base = ((Number) section.get("y")).intValue() << 4;
            Map<String, Object> states = (Map<String, Object>) section.get("block_states");
            List<Object> palette = states == null ? Collections.emptyList() : (List<Object>) states.get("palette");
            long[] packed = states != null && states.get("data") instanceof long[] ? (long[]) states.get("data") : null;
            int bits = Math.max(4, 32 - Integer.numberOfLeadingZeros(Math.max(0, palette.size() - 1)));
            int[] ids = new int[palette.size()];
            for (int p = 0; p < ids.length; p++) {
                ids[p] = block(String.valueOf(((Map<String, Object>) palette.get(p)).get("Name")));
            }
            byte[] nibbles = bytes(section.get("data"));
            for (int i = 0; i < 4096; i++) {
                int x = i & 15;
                int z = i >> 4 & 15;
                int y = base + (i >> 8);
                if (y < 0 || y > 127) {
                    continue;
                }
                int at = x << 11 | z << 7 | y;
                int entry = packed == null ? 0 : unpack(packed, bits, i);
                int block = entry < ids.length ? ids[entry] : 0;
                low[at] = (byte) block;
                upper[at] = (byte) (block >> 8);
                int n = x << 8 | (y & 15) << 4 | z; // the metadata's own order
                int meta = nibbles == null ? 0 : nibbles[n >> 1] >> ((n & 1) << 2) & 15;
                data[at >> 1] |= (byte) (meta << ((at & 1) << 2));
            }
        }
    }

    /** Entry {@code index} of a packed array of {@code bits}-wide entries, none spanning two longs. */
    static int unpack(long[] packed, int bits, int index) {
        int perLong = 64 / bits;
        long word = packed[index / perLong];
        return (int) (word >>> (index % perLong * bits) & (1L << bits) - 1);
    }

    private static byte[] bytes(Object value) {
        if (!(value instanceof ByteBuffer)) {
            return null;
        }
        ByteBuffer b = ((ByteBuffer) value).duplicate();
        byte[] out = new byte[b.remaining()];
        b.get(out);
        return out;
    }
}
