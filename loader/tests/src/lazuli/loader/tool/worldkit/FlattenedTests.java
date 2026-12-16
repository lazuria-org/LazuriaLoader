package lazuli.loader.tool.worldkit;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A host save a StationAPI pack wrote (the combo host, round 3): its chunks keep flattened sections, and the
 * oracle's save reader read none of them.
 */
public final class FlattenedTests {
    private FlattenedTests() {
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    public static void testPackedEntriesDoNotSpanLongs() {
        long[] packed = new long[2];
        // 5 bits: 12 entries per long, the 4 high bits of each long unused
        for (int i = 0; i < 14; i++) {
            packed[i / 12] |= (long) (i + 3) << (i % 12 * 5);
        }
        for (int i = 0; i < 14; i++) {
            check(Flattened.unpack(packed, 5, i) == i + 3, "entry " + i);
        }
    }

    public static void testASectionReadsAsBetaChunkArrays() {
        List<Object> palette = new ArrayList<>();
        for (String name : new String[] {"minecraft:air", "minecraft:stone", "modloader:block_300"}) {
            Map<String, Object> state = new LinkedHashMap<>();
            state.put("Name", name);
            palette.add(state);
        }
        long[] packed = new long[256]; // 4 bits: 16 entries per long
        int stone = (2 << 4 | 3) << 4 | 5; // x 5, local y 2, z 3
        int wide = (15 << 4 | 15) << 4 | 15;
        packed[stone / 16] |= 1L << (stone % 16 * 4);
        packed[wide / 16] |= 2L << (wide % 16 * 4);
        byte[] nibbles = new byte[2048];
        int at = 5 << 8 | 2 << 4 | 3; // the metadata's order: x, y, z
        nibbles[at >> 1] |= (byte) (7 << ((at & 1) << 2));
        Map<String, Object> states = new LinkedHashMap<>();
        states.put("palette", palette);
        states.put("data", packed);
        Map<String, Object> section = new LinkedHashMap<>();
        section.put("y", (byte) 1);
        section.put("block_states", states);
        section.put("data", java.nio.ByteBuffer.wrap(nibbles));
        byte[] low = new byte[32768];
        byte[] upper = new byte[32768];
        byte[] data = new byte[16384];
        Flattened.read(Arrays.<Object>asList(section), low, upper, data);
        int beta = 5 << 11 | 3 << 7 | 18;
        check(low[beta] == 1 && upper[beta] == 0, "stone at 5 18 3");
        check((data[beta >> 1] >> ((beta & 1) << 2) & 15) == 7, "its metadata 7");
        int top = 15 << 11 | 15 << 7 | 31;
        check((low[top] & 255 | (upper[top] & 255) << 8) == 300, "a wide id at 15 31 15");
        check(low[0] == 0 && low[5 << 11 | 3 << 7 | 2] == 0, "air elsewhere");
    }

    public static void testNamesReadAsBetaNumbers() {
        check(Flattened.block("minecraft:grass_block") == 2 && Flattened.block("minecraft:oak_trapdoor") == 96,
                "Beta's blocks");
        check(Flattened.item("minecraft:coal") == 263 && Flattened.item("minecraft:shears") == 359
                && Flattened.item("minecraft:music_disc_cat") == 2257, "Beta's items");
        check(Flattened.item("minecraft:oak_sign") == 323 && Flattened.item("minecraft:cobblestone") == 4,
                "an item by its item's number first, a block in a stack by the block's");
        check(Flattened.block("modloader:block_4094") == 4094 && Flattened.item("modloader:item_5277") == 5277,
                "a mod's numbered block and item");
        check(Flattened.block("nfc:zinc_ore") == Flattened.UNNAMED, "a name of neither kind");
    }
}
