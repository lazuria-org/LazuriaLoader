package lazuli.loader.adapter.bridge125.api.era;

import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import lazuli.loader.adapter.bridge125.api.FixedIds;
import lazuli.loader.adapter.bridge125.api.Ids;
import lazuli.loader.adapter.bridge125.api.ModLoader;
import net.minecraft.block.Block;
import net.minecraft.item.Item;

/**
 * A 1.2.5-only block or item {@link Vanilla} builds at a number another ecosystem's mod already holds (rule
 * {@code ids.era125-vanilla}). Beta's constructors put the new object over the old one (MangoPack's ID Resolver
 * hands a game-package class its asked number), so the classic mod's blocks in a world would read as 1.2.5's
 * cauldron. With several ecosystems the tables are copied before each holder builds; a constant built over another
 * object gives the number back to that object and takes the number {@code config/bridge-1.2.5.cfg} gave it at an
 * earlier launch, else a free one ({@link Ids#newBlock}, {@link Ids}'s highest free item number), saved there
 * ({@link FixedIds#moved}): a world keeps the 1.2.5 blocks it holds. Alone, 1.2.5's numbers are free on Beta and
 * nothing moves.
 */
final class Displaced {
    private final Object[] blocks;
    private final Object[] items;
    private final List<Object> blockTables = new ArrayList<>();
    private final List<Object> itemTables = new ArrayList<>();
    private final boolean saved;

    private Displaced(boolean saved) {
        this.saved = saved;
        blocks = Block.BY_ID.clone();
        items = Item.BY_ID.clone();
        for (Object table : tables(Block.class, Block.BY_ID.length)) {
            blockTables.add(copy(table));
        }
        for (Object table : tables(Item.class, Item.BY_ID.length)) {
            itemTables.add(copy(table));
        }
    }

    /**
     * The tables before a holder builds, with several ecosystems; null alone. {@code saved}: the numbers moved go to
     * {@code config/bridge-1.2.5.cfg} (a game, not a test).
     */
    static Displaced before(boolean saved) {
        return Ids.shared() ? new Displaced(saved) : null;
    }

    private int moved(String key, boolean block, java.util.function.IntSupplier next) {
        return saved ? FixedIds.moved(key, block, next) : next.getAsInt();
    }

    /** Moves the constant when it was built over another ecosystem's block or item. */
    void move(Object constant) {
        if (constant instanceof Block) {
            Block block = (Block) constant;
            Object held = blocks[block.id];
            if (held != null && held != block) {
                int asked = block.id;
                int to = moved("minecraft125.block." + asked, true, () -> Ids.newBlock(
                        block.getTranslationKey(), asked, new boolean[Block.BY_ID.length]));
                log("block", block.getTranslationKey(), block.id, held, to);
                Ids.moved(asked, to);
                swap(Block.class, Block.BY_ID.length, blockTables, block.id, to);
                Block.BY_ID[to] = block;
                Block.BY_ID[block.id] = (Block) held;
                setId(block, Block.class, idField(Block.class, Block.STONE, 1, Block.GRASS, 2), to);
            }
        } else if (constant instanceof Item) {
            Item item = (Item) constant;
            Object held = items[item.id];
            if (held != null && held != item) {
                int to = moved("minecraft125.item." + item.id, false, () -> Ids.highestItem(
                        item.getTranslationKey()));
                log("item", item.getTranslationKey(), item.id, held, to);
                Ids.moved(item.id, to);
                swap(Item.class, Item.BY_ID.length, itemTables, item.id, to);
                Item.BY_ID[to] = item;
                Item.BY_ID[item.id] = (Item) held;
                setId(item, Item.class, idField(Item.class, Item.IRON_SHOVEL, 256, Item.STICK, 280), to);
            }
        }
    }

    private static void log(String kind, String key, int id, Object held, int to) {
        ModLoader.getLogger().warning("1.2.5 bridge: ids.era125-vanilla: the 1.2.5 " + kind + " " + key + " would take "
                + id + ", which " + held.getClass().getName() + " holds; it takes " + to);
    }

    /** Each per-number table of the type (but the object table itself): the moved number's entries go to {@code to}. */
    private static void swap(Class<?> type, int length, List<Object> saved, int from, int to) {
        List<Object> tables = tables(type, length);
        for (int i = 0; i < tables.size(); i++) {
            Object table = tables.get(i);
            Array.set(table, to, Array.get(table, from));
            Array.set(table, from, Array.get(saved.get(i), from));
        }
    }

    /** The static arrays of the type as long as its object table, but that table. */
    private static List<Object> tables(Class<?> type, int length) {
        List<Object> out = new ArrayList<>();
        for (Field field : type.getDeclaredFields()) {
            if (Modifier.isStatic(field.getModifiers()) && field.getType().isArray()
                    && !field.getType().getComponentType().isAssignableFrom(type)) {
                try {
                    field.setAccessible(true);
                    Object table = field.get(null);
                    if (table != null && Array.getLength(table) == length) {
                        out.add(table);
                    }
                } catch (IllegalAccessException | RuntimeException error) {
                    // a table the bridge cannot read stays as the constructor left it
                }
            }
        }
        return out;
    }

    private static Object copy(Object table) {
        Object out = Array.newInstance(table.getClass().getComponentType(), Array.getLength(table));
        System.arraycopy(table, 0, out, 0, Array.getLength(table));
        return out;
    }

    /** The final int field that holds the number: the one two known objects hold their own numbers in. */
    private static Field idField(Class<?> type, Object first, int firstId, Object second, int secondId) {
        for (Field field : type.getDeclaredFields()) {
            if (!Modifier.isStatic(field.getModifiers()) && field.getType() == int.class) {
                try {
                    field.setAccessible(true);
                    if (field.getInt(first) == firstId && field.getInt(second) == secondId) {
                        return field;
                    }
                } catch (IllegalAccessException | RuntimeException error) {
                    // not this one
                }
            }
        }
        throw new IllegalStateException("1.2.5 bridge: no number field in " + type.getName());
    }

    private static void setId(Object object, Class<?> type, Field field, int to) {
        try {
            field.setInt(object, to);
        } catch (IllegalAccessException error) {
            throw new IllegalStateException("1.2.5 bridge: cannot move " + object + " in " + type.getName(), error);
        }
    }
}
