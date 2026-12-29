package lazuria.tests.accept.guest.together.evening;

import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;

/**
 * Where the builder keeps what its pack has no room for: chests under the floor, which the host saves with its world. What
 * the legs of an evening made filled the pack before the last of them, and the host's restart asks for all of it again.
 */
final class Store {
    private static final int CHEST = 54;
    private static final int CHESTS = 6;
    private static final int DEPTH = 6;
    private final Hands h;

    Store(Hands h) {
        this.h = h;
    }

    private Inventory chest(int number) {
        int x = 2 * number; // apart, so that no two are one
        int y = Clicks.Y - DEPTH;
        if (h.world().getBlock(x, y, 0) != CHEST) {
            h.scene(x, y, 0, CHEST, 0);
        }
        BlockEntity entity = h.world().getBlockEntity(x, y, 0);
        return (Inventory) entity;
    }

    /** Takes the stack in the builder's place, with all it carries. */
    void keep(int place) {
        ItemStack stack = h.player(Clicks.BUILDER).inventory.items[place];
        for (int number = 0; number < CHESTS; number++) {
            Inventory chest = chest(number);
            for (int i = 0; i < chest.getSize(); i++) {
                if (chest.getItem(i) == null) {
                    h.give(Clicks.BUILDER, place, null);
                    chest.setItem(i, stack);
                    return;
                }
            }
        }
        h.fail("the store is full");
    }

    /** All that lies there. */
    Map<String, Integer> kept() {
        Map<String, Integer> out = new LinkedHashMap<>();
        for (int number = 0; number < CHESTS; number++) {
            Inventory chest = chest(number);
            for (int i = 0; i < chest.getSize(); i++) {
                if (chest.getItem(i) != null) {
                    out.merge(Clicks.key(chest.getItem(i)), chest.getItem(i).size, Integer::sum);
                }
            }
        }
        return out;
    }

    /** So many of the thing come back into the pack's free places, whole stacks. */
    void fetch(String thing, int count) {
        ItemStack[] items = h.player(Clicks.BUILDER).inventory.items;
        int left = count;
        for (int number = 0; number < CHESTS; number++) {
            Inventory chest = chest(number);
            for (int i = 0; i < chest.getSize() && left > 0; i++) {
                ItemStack stack = chest.getItem(i);
                int place = stack != null && Clicks.key(stack).equals(thing) ? free(items) : -1;
                if (place >= 0) {
                    h.give(Clicks.BUILDER, place, new int[] {stack.id, stack.getDamage(), stack.size});
                    items[place] = stack; // with what it carries beside its number
                    chest.setItem(i, null);
                    left -= stack.size;
                }
            }
        }
    }

    private static int free(ItemStack[] items) {
        for (int place = items.length - 1; place >= 0; place--) {
            if (items[place] == null) {
                return place;
            }
        }
        return -1;
    }
}
