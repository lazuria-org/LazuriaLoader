package lazuria.tools.worldkit.game;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import lazuria.hooks.b173.Access;
import lazuria.tools.worldkit.ClassOwners;
import net.minecraft.block.Block;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;

/** The registry snapshot, every entry attributed to its archive ({@link Attribution}). */
final class Catalog {
    /** One block id. */
    static final class BlockKind {
        int id;
        Block block;
        /** The item that places the block (its own id on the game's numbering), or -1. */
        int item = -1;
        List<Integer> metas;
        String owner;
        String material;
        Class<?> blockEntity;
        String key;
    }

    /** One item id. */
    static final class ItemKind {
        int id;
        Item item;
        List<Integer> damages;
        String owner;
        String key;
        boolean ofBlock;
    }

    /** One entity id. */
    static final class EntityKind {
        int id;
        String key;
        Class<?> type;
        String owner;
        boolean living;
    }

    /** One block entity class. */
    static final class BlockEntityKind {
        String key;
        Class<?> type;
        String owner;
        boolean inventory;
    }

    final List<BlockKind> blocks = new ArrayList<>();
    final List<ItemKind> items = new ArrayList<>();
    final List<EntityKind> entities = new ArrayList<>();
    final List<BlockEntityKind> blockEntities = new ArrayList<>();
    final Attribution attribution;

    Catalog(Attribution attribution) {
        this.attribution = attribution;
        Map<Integer, Integer> placers = placers();
        for (int id = 1; id < Block.BY_ID.length; id++) {
            Block block = Block.BY_ID[id];
            if (block == null) {
                continue;
            }
            BlockKind k = new BlockKind();
            k.id = id;
            k.block = block;
            k.item = placers.getOrDefault(id, -1);
            k.metas = Survey.metas(block, k.item);
            k.owner = attribution.ofBlock(id, block);
            k.material = Survey.material(block);
            k.blockEntity = Survey.blockEntity(block);
            k.key = safeKey(block);
            blocks.add(k);
        }
        for (int id = 0; id < Item.BY_ID.length; id++) {
            Item item = Item.BY_ID[id];
            if (item == null) {
                continue;
            }
            ItemKind k = new ItemKind();
            k.id = id;
            k.item = item;
            int placed = placed(id, item);
            k.ofBlock = placed > 0;
            k.damages = Survey.damages(item);
            k.owner = k.ofBlock ? attribution.ofBlock(placed, Block.BY_ID[placed]) : attribution.ofItem(id, item);
            k.key = safeKey(item);
            items.add(k);
        }
        Map<String, Integer> ids = new TreeMap<>();
        for (Map.Entry<?, ?> e : ((Map<?, ?>) Access.entities_by_id(null)).entrySet()) {
            ids.put(((Class<?>) e.getValue()).getName(), ((Number) e.getKey()).intValue());
        }
        for (Map.Entry<?, ?> e : new TreeMap<Object, Object>((Map<?, ?>) Access.entities_by_key(null)).entrySet()) {
            EntityKind k = new EntityKind();
            k.key = String.valueOf(e.getKey());
            k.type = (Class<?>) e.getValue();
            Integer id = ids.get(k.type.getName());
            k.id = id == null ? -1 : id;
            k.owner = attribution.ofClass(k.type);
            k.living = MobEntity.class.isAssignableFrom(k.type);
            entities.add(k);
        }
        Map<String, Class<?>> types = new TreeMap<>();
        for (Map.Entry<?, ?> e : ((Map<?, ?>) Access.block_entities_by_type(null)).entrySet()) {
            if (e.getKey() == null) { // a mod registered a name for no class
                System.out.println("[worldkit] block entity " + e.getValue() + " has no class");
                continue;
            }
            types.put(String.valueOf(e.getValue()), (Class<?>) e.getKey());
        }
        for (Map.Entry<String, Class<?>> e : types.entrySet()) {
            BlockEntityKind k = new BlockEntityKind();
            k.key = e.getKey();
            k.type = e.getValue();
            k.owner = attribution.ofClass(k.type);
            k.inventory = Inventory.class.isAssignableFrom(k.type);
            blockEntities.add(k);
        }
    }

    /**
     * The block an item places: the block of its number below 256, else a block item's own block. A block item
     * is on its block's number under the game's numbering, and on a number of its own under StationAPI's.
     * 0 when it places none.
     */
    private static int placed(int id, Item item) {
        if (id < 256) {
            return id < Block.BY_ID.length && Block.BY_ID[id] != null ? id : 0;
        }
        if (!(item instanceof BlockItem)) {
            return 0;
        }
        int block;
        try {
            block = ((Number) Access.block_item_block(item)).intValue();
        } catch (RuntimeException | LinkageError error) {
            block = id;
        }
        return block > 0 && block < Block.BY_ID.length && Block.BY_ID[block] != null ? block : 0;
    }

    /**
     * Each block's item: the one on the block's own number when it places that block, else the first that does,
     * else an item on the block's number that is no block item.
     */
    private static Map<Integer, Integer> placers() {
        Map<Integer, Integer> out = new java.util.HashMap<>();
        for (int id = 0; id < Item.BY_ID.length; id++) {
            Item item = Item.BY_ID[id];
            int block = item == null ? 0 : placed(id, item);
            if (block > 0 && (block == id || !out.containsKey(block))) {
                out.put(block, id);
            }
        }
        for (int id = 1; id < Math.min(Block.BY_ID.length, Item.BY_ID.length); id++) {
            if (Block.BY_ID[id] != null && Item.BY_ID[id] != null && !out.containsKey(id) && placed(id, Item.BY_ID[id]) == 0) {
                out.put(id, id); // a mod's own item class on its block's number, which places the block in its own code
            }
        }
        return out;
    }

    static String mod(String owner) {
        return ClassOwners.mod(owner);
    }

    /** The mod an item id belongs to (a block item's: its block's), or {@code unknown}. */
    String modOfItem(int id) {
        for (ItemKind k : items) {
            if (k.id == id) {
                return mod(k.owner);
            }
        }
        return "unknown";
    }

    /** The block entity key a class is registered under, or {@code -}. */
    String blockEntityKey(Class<?> type) {
        for (BlockEntityKind k : blockEntities) {
            if (k.type == type) {
                return k.key;
            }
        }
        return "-";
    }

    private static String safeKey(Object thing) {
        try {
            return thing instanceof Block ? ((Block) thing).getTranslationKey() : ((Item) thing).getTranslationKey();
        } catch (RuntimeException | LinkageError error) {
            return "?";
        }
    }
}
