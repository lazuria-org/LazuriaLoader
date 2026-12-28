package lazuria.mods.bridge125.api;

import java.util.BitSet;
import net.minecraft.block.Block;
import net.minecraft.item.Item;

/**
 * Where the 1.2.5 bridge picks numeric block and item ids. Alone in the game, Forge 1.2.5's
 * {@code Configuration} rule inside Beta 1.7.3's range of {@code Block.BY_ID}. With several ecosystems
 * (docs/resolver/ids.md, "Ids", rule {@code ids.era125-choice}) a new number is one no ecosystem holds: its block
 * and its item slot are empty, the resolver's plan does not reserve it for a classic mod, and the bridge has not
 * handed it out; the asked number when it is so, else the highest such number, above 255 when ids are wide. The
 * configuration saves it, and the next launch's plan reserves it before StationAPI numbers its own.
 */
public final class Ids {
    /** Set by the launch when several ecosystems share the game. */
    private static final String SHARED = "lazuria.resolve.ids";
    private static final String RESERVED = "lazuria.resolve.reserved.";
    /** The numbers mods' own files claim: the plan's reservations without the last launch's record. */
    private static final String CLAIMED = "lazuria.resolve.claimed.";
    private static final int FORGE_BLOCKS = 4096;
    private static final BitSet HANDED = new BitSet();
    /** Those of {@link #HANDED} given to a block, which may still be to build. */
    private static final BitSet HANDED_BLOCKS = new BitSet();
    /** Each number a 1.2.5 object asked and did not get, to the one it got (blocks and item numbers alike). */
    private static final java.util.Map<Integer, Integer> MOVED = new java.util.concurrent.ConcurrentHashMap<>();
    /** The same from the number it got: several mods of a pack ask one number, and each got another. */
    private static final java.util.Map<Integer, Integer> ASKED = new java.util.concurrent.ConcurrentHashMap<>();
    private static BitSet reserved;
    private static BitSet claimed;

    private Ids() {
    }

    /** Whether several ecosystems share the game: the plan's choice, not Forge's alone. */
    public static boolean shared() {
        return System.getProperty(SHARED) != null;
    }

    /**
     * A new block id property: the default when free, and with several ecosystems its neighbours too ({@link #open}),
     * else the highest free id. Alone, free is Forge's: no block and no other property of the same configuration holds
     * it.
     *
     * @param claimed the ids the configuration's block properties hold
     * @throws RuntimeException when Beta has no free id, with Forge's message
     */
    public static int newBlock(String key, int wanted, boolean[] claimed) {
        if (freeBlock(wanted, claimed) && (!shared() || open(wanted - 1, claimed) && open(wanted + 1, claimed))) {
            return hand(wanted);
        }
        for (int id = shared() ? roomy(claimed) : highest(claimed); id >= 0; id--) {
            if (freeBlock(id, claimed)) {
                if (wanted >= Block.BY_ID.length || shared()) {
                    ModLoader.getLogger().warning("1.2.5 bridge: block id " + wanted + " of " + key
                            + " is taken or above Beta's " + (Block.BY_ID.length - 1) + "; it takes " + id);
                }
                moved(wanted, id);
                return hand(id);
            }
        }
        throw new RuntimeException("No more block ids available for " + key);
    }

    /**
     * The highest free id below 4096, which is all Forge 1.2.5 has: its mods keep an id in 12 bits and in tables of
     * 4096. A wider table's own top when none is free there.
     */
    private static int highest(boolean[] claimed) {
        for (int id = Math.min(FORGE_BLOCKS, Block.BY_ID.length) - 1; id > 0; id--) {
            if (freeBlock(id, claimed)) {
                return id;
            }
        }
        return Block.BY_ID.length - 1;
    }

    /**
     * Where the search for a free id starts with several ecosystems: the highest free id with both neighbours free,
     * so a block asked next to this one gets its neighbour and this number never has to move. A mod may have read it
     * already: Extra Bees builds its hive before it asks its next block, and a hive moved in the file alone was
     * another block's number at the next launch. {@link #highest} when no id has that room.
     */
    private static int roomy(boolean[] claimed) {
        for (int id = Math.min(FORGE_BLOCKS, Block.BY_ID.length) - 2; id > 1; id--) {
            if (freeBlock(id, claimed) && freeBlock(id - 1, claimed) && freeBlock(id + 1, claimed)) {
                return id;
            }
        }
        return highest(claimed);
    }

    /**
     * Whether the mod's next ask can have the number beside its default, or it holds that one itself. When another's
     * block is there the default is not given: a mod reads a number as it gets it, so it cannot be moved to a pair of
     * free ones once the neighbour is asked for (Railcraft's elevator stood at 207 and at 4095 at the next launch).
     */
    private static boolean open(int id, boolean[] claimed) {
        return id > 0 && id < claimed.length && claimed[id] || freeBlock(id, claimed);
    }

    /** The id {@code step} beside a block id given before, when it is free and no wider than Forge's, else -1. */
    public static int beside(int given, int step, boolean[] claimed) {
        return given + step < FORGE_BLOCKS && freeBlock(given + step, claimed) ? hand(given + step) : -1;
    }

    /** Notes that a 1.2.5 object asking {@code asked} got {@code given} (an item's number, or a block's id). */
    public static void moved(int asked, int given) {
        if (asked != given) {
            MOVED.put(asked, given);
            ASKED.put(given, asked);
        }
    }

    /**
     * The number the object that asked {@code number} last holds: another one when this game moved it, else the same. What
     * a test plays by the original's numbers reaches the same object.
     */
    public static int now(int number) {
        return MOVED.getOrDefault(number, number);
    }

    /** The number a 1.2.5 object asked when this game moved it to {@code number}, else {@code number}. */
    public static int before(int number) {
        return ASKED.getOrDefault(number, number);
    }

    /**
     * A new item id property with several ecosystems ({@code value} is the item's id less 256, as Forge's items
     * take it): the default when its number is free or the game's own, else the highest free number. Alone the
     * default stands. A default on a number of the game's is no item's (Extra Bees keeps its first bee species,
     * 65, among its item ids, on the painting's number, and GraviSuite the corner of its display, 1, on the iron
     * pickaxe's); moved, it left Forestry's allele table.
     */
    public static int newItem(String key, int wanted) {
        if (!shared() || gameItem(wanted + 256) || freeItem(wanted + 256)) {
            return wanted;
        }
        int number = highestItem(key);
        ModLoader.getLogger().warning("1.2.5 bridge: item id " + wanted + " of " + key + " is taken; it takes "
                + (number - 256));
        moved(wanted + 256, number);
        return number - 256;
    }

    /**
     * Whether 1.2.5's own game has an item of the number, by the number: the class of the item here has no package
     * of the game's where the game runs by its official names.
     */
    private static boolean gameItem(int number) {
        return number >= 256 && number <= 385 || number >= 2256 && number <= 2266;
    }

    /** Whether the number is one of the game's own blocks (Beta's, to 96) or items. */
    static boolean games(String kind, int number) {
        return number <= 96 || kind.equals("item") && gameItem(number);
    }

    /** The highest free item number, handed out. */
    public static int highestItem(String key) {
        for (int number = Item.BY_ID.length - 1; number > 256; number--) {
            if (freeItem(number)) {
                HANDED.set(number);
                return number;
            }
        }
        throw new RuntimeException("No more item ids available for " + key);
    }

    /** Notes an item id a configuration holds, so no new item or block takes its number. */
    public static void configuredItem(int value) {
        if (value + 256 > 0) {
            HANDED.set(value + 256);
        }
    }

    /**
     * A block id a configuration already holds. Beta stores one byte per block, so an id above its
     * range stops the game instead of being cut short in the world.
     */
    public static int configuredBlock(String key, int id) {
        if (id < 0 || id >= Block.BY_ID.length) {
            throw new IllegalStateException("bridge125.block-id: the configured block id " + id + " of " + key
                    + " is outside Beta 1.7.3's 0 to " + (Block.BY_ID.length - 1) + "; change it in the mod's"
                    + " configuration file");
        }
        return hand(id);
    }

    /**
     * The top of a 1.2.5 mod's own search for a free block id, 255 in its code: with several ecosystems and wide ids,
     * the wide table's (rule {@code ids.era125-search}).
     */
    public static int searchTop(int bound) {
        return shared() && Block.BY_ID.length > 256 ? Math.min(FORGE_BLOCKS, Block.BY_ID.length) - 1 : bound;
    }

    /**
     * The block table a mod's own search reads: with several ecosystems, a number whose item slot is held, that the
     * bridge handed out or that a mod's own file claims reads as taken (stone), so the block found also has its item's
     * number. A number only the last launch's record holds reads as free: it may be the searching mod's own.
     */
    public static Block[] searchTable() {
        if (!shared()) {
            return Block.BY_ID;
        }
        Block[] view = Block.BY_ID.clone();
        for (int id = 1; id < view.length; id++) {
            if (view[id] == null && (HANDED.get(id) || claimed().get(id)
                    || id < Item.BY_ID.length && Item.BY_ID[id] != null)) {
                view[id] = Block.STONE;
            }
        }
        return view;
    }

    /**
     * The item table a mod's own search for a free item number reads: with several ecosystems, a number whose block
     * slot is held, that the bridge handed out or that a mod's own file claims reads as taken (an iron shovel), as
     * {@link #searchTable} does for blocks.
     */
    public static Item[] searchItems() {
        if (!shared()) {
            return Item.BY_ID;
        }
        Item[] view = Item.BY_ID.clone();
        for (int id = 1; id < view.length; id++) {
            if (view[id] == null && (HANDED.get(id) || claimed().get(id)
                    || id < Block.BY_ID.length && Block.BY_ID[id] != null)) {
                view[id] = Item.IRON_SHOVEL;
            }
        }
        return view;
    }

    private static int hand(int id) {
        HANDED.set(id);
        HANDED_BLOCKS.set(id);
        return id;
    }

    /** Whether the number is promised to a block no one has built yet: an item on it would be lost under the block's. */
    static boolean blockToCome(int number) {
        return HANDED_BLOCKS.get(number) && Block.BY_ID[number] == null;
    }

    /** Free for a new block: alone, Forge's rule; shared, its item slot too, and the plan's and bridge's. */
    public static boolean freeBlock(int id, boolean[] claimed) {
        if (id < 0 || id >= Block.BY_ID.length || Block.BY_ID[id] != null || claimed[id]) {
            return false;
        }
        if (!shared()) {
            return true;
        }
        return id >= 256 ? freeItem(id) : id > 0 && !HANDED.get(id) && !reserved().get(id);
    }

    /** Free for an item number: no block or item holds it, the plan does not reserve it, the bridge did not hand it. */
    private static boolean freeItem(int number) {
        return number > 0 && number < Item.BY_ID.length && Item.BY_ID[number] == null
                && (number >= Block.BY_ID.length || Block.BY_ID[number] == null) && !HANDED.get(number)
                && !reserved().get(number);
    }

    /** The block and item numbers the plan reserves for classic mods ({@code 1-3 7}). */
    private static synchronized BitSet reserved() {
        if (reserved == null) {
            reserved = numbers(RESERVED);
        }
        return reserved;
    }

    private static synchronized BitSet claimed() {
        if (claimed == null) {
            claimed = numbers(CLAIMED);
        }
        return claimed;
    }

    /** A property's block and item ranges ({@code 1-3 7}) as one set. */
    private static BitSet numbers(String property) {
        BitSet out = new BitSet();
        for (String kind : new String[] {"block", "item"}) {
            for (String part : System.getProperty(property + kind, "").trim().split(" +")) {
                int dash = part.indexOf('-', 1);
                if (!part.isEmpty()) {
                    out.set(Integer.parseInt(dash < 0 ? part : part.substring(0, dash)),
                            Integer.parseInt(dash < 0 ? part : part.substring(dash + 1)) + 1);
                }
            }
        }
        return out;
    }
}
