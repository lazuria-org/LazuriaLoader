package lazuli.loader.tool.worldkit.game;

import net.minecraft.block.Block;
import net.minecraft.item.Item;

/**
 * Data files name blocks and items by reference, so a layout survives an id remap: a number, or
 * {@code id:N}, {@code key:TRANSLATION_KEY} (as the game reports it, such as {@code tile.foo}), or
 * {@code class:NAME} (a simple or dotted runtime class name; the lowest id wins). Unknown references
 * resolve to {@code -1} and the placement that named them is recorded as failed.
 */
final class Refs {
    private final Catalog catalog;

    Refs(Catalog catalog) {
        this.catalog = catalog;
    }

    int block(String ref) {
        if (ref == null) {
            return -1;
        }
        Integer plain = number(ref);
        if (plain != null) {
            return plain;
        }
        for (Catalog.BlockKind k : catalog.blocks) {
            if (matches(ref, k.key, k.block.getClass())) {
                return k.id;
            }
        }
        return -1;
    }

    int item(String ref) {
        if (ref == null) {
            return -1;
        }
        Integer plain = number(ref);
        if (plain != null) {
            return plain;
        }
        for (Catalog.ItemKind k : catalog.items) {
            if (matches(ref, k.key, k.item.getClass())) {
                return k.id;
            }
        }
        int block = block(ref);
        return block > 0 && block < Item.BY_ID.length && Item.BY_ID[block] != null ? block : -1;
    }

    /** The entity key a reference names ({@code entity:KEY}, {@code class:NAME} or a plain key). */
    String entity(String ref) {
        String bare = ref.startsWith("entity:") ? ref.substring(7) : ref;
        for (Catalog.EntityKind k : catalog.entities) {
            if (k.key.equals(bare) || ref.startsWith("class:") && sameClass(ref.substring(6), k.type)) {
                return k.key;
            }
        }
        return null;
    }

    static boolean exists(int id) {
        return id > 0 && id < Block.BY_ID.length && Block.BY_ID[id] != null;
    }

    private static Integer number(String ref) {
        String bare = ref.startsWith("id:") ? ref.substring(3) : ref;
        try {
            return Integer.valueOf(bare);
        } catch (NumberFormatException notNumber) {
            return null;
        }
    }

    private static boolean matches(String ref, String key, Class<?> type) {
        if (ref.startsWith("key:")) {
            return ref.substring(4).equals(key);
        }
        return ref.startsWith("class:") && sameClass(ref.substring(6), type);
    }

    private static boolean sameClass(String name, Class<?> type) {
        return type.getName().equals(name) || type.getSimpleName().equals(name);
    }
}
