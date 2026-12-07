package lazuli.loader.tool.worldkit.game;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import lazuli.loader.hooks.b173.Access;
import lazuli.loader.tool.worldkit.ClassOwners;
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
        for (int id = 1; id < Block.BY_ID.length; id++) {
            Block block = Block.BY_ID[id];
            if (block == null) {
                continue;
            }
            BlockKind k = new BlockKind();
            k.id = id;
            k.block = block;
            k.metas = Survey.metas(block);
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
            k.ofBlock = id < Block.BY_ID.length && Block.BY_ID[id] != null && (id < 256 || item instanceof BlockItem);
            k.damages = Survey.damages(item);
            k.owner = k.ofBlock ? attribution.ofBlock(id, Block.BY_ID[id]) : attribution.ofItem(id, item);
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
