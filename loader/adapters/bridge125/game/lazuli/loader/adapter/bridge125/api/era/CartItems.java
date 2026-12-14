package lazuli.loader.adapter.bridge125.api.era;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.entity.vehicle.MinecartEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/**
 * Forge 1.2.5's minecart registry: the item that places each cart class and kind, and back. Beta's three
 * carts are registered from the start, with Beta's own cart items, as Forge registers 1.2.5's.
 */
public final class CartItems {
    /** A cart class and Beta's kind number ({@code type}). */
    private static final class Key {
        final Class<?> type;
        final int kind;

        Key(Class<?> type, int kind) {
            this.type = type;
            this.kind = kind;
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof Key && ((Key) other).type == type && ((Key) other).kind == kind;
        }

        @Override
        public int hashCode() {
            return type.hashCode() * 31 + kind;
        }
    }

    private static final Map<Key, ItemStack> ITEMS = new LinkedHashMap<>();

    static {
        ITEMS.put(new Key(MinecartEntity.class, 0), new ItemStack(Item.MINECART));
        ITEMS.put(new Key(MinecartEntity.class, 1), new ItemStack(Item.CHEST_MINECART));
        ITEMS.put(new Key(MinecartEntity.class, 2), new ItemStack(Item.FURNACE_MINECART));
    }

    private CartItems() {
    }

    public static synchronized void register(Class<?> cart, int kind, ItemStack item) {
        ITEMS.put(new Key(cart, kind), item);
    }

    public static synchronized void remove(Class<?> cart, int kind) {
        ITEMS.remove(new Key(cart, kind));
    }

    /** A copy of the item registered for the class and kind, or {@code null}. */
    public static synchronized ItemStack itemFor(Class<?> cart, int kind) {
        ItemStack item = ITEMS.get(new Key(cart, kind));
        return item == null ? null : item.copy();
    }

    private static synchronized Key keyFor(ItemStack stack) {
        for (Map.Entry<Key, ItemStack> entry : ITEMS.entrySet()) {
            ItemStack item = entry.getValue();
            if (stack != null && item.id == stack.id && item.getMetadata() == stack.getMetadata()) {
                return entry.getKey();
            }
        }
        return null;
    }

    /** The cart class an item places, or {@code null}. */
    public static Class<?> classFor(ItemStack stack) {
        Key key = keyFor(stack);
        return key == null ? null : key.type;
    }

    /** The cart kind an item places, or -1. */
    public static int kindFor(ItemStack stack) {
        Key key = keyFor(stack);
        return key == null ? -1 : key.kind;
    }

    public static synchronized Set<ItemStack> all() {
        Set<ItemStack> items = new LinkedHashSet<>();
        for (ItemStack item : ITEMS.values()) {
            items.add(item.copy());
        }
        return items;
    }
}
