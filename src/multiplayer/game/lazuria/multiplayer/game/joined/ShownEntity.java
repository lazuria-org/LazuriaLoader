package lazuria.multiplayer.game.joined;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.inventory.slot.InventorySlot;

/**
 * Whether what a guest has open works on a block entity, which the host's data then leaves in place (rule
 * {@code guest.block-entity-rebuilt}): a slot's inventory is the block entity, or the menu or the screen keeps it in a
 * field, itself or in an object of the mod's (Forestry's machines inside their block entity). Railcraft's rolling
 * machine has its slots on a grid of its own, so its block entity was built anew under the open screen, which closed.
 */
final class ShownEntity {
    private ShownEntity() {
    }

    static boolean by(Object menu, Object screen, BlockEntity entity) {
        return menu instanceof net.minecraft.inventory.menu.InventoryMenu
                && inSlots((net.minecraft.inventory.menu.InventoryMenu) menu, entity)
                || kept(menu, entity, 2) || kept(screen, entity, 2);
    }

    /** The inventory a slot keeps private. */
    private static boolean inSlots(net.minecraft.inventory.menu.InventoryMenu menu, BlockEntity entity) {
        Field inventory = null;
        for (Field field : InventorySlot.class.getDeclaredFields()) {
            inventory = field.getType() == Inventory.class ? field : inventory;
        }
        if (inventory == null) {
            return true; // no way to tell: the menu keeps what it has
        }
        for (Object slot : menu.slots) {
            if (value(inventory, slot) == entity) {
                return true;
            }
        }
        return false;
    }

    /** Only a mod's own classes are looked into: a game's screen or menu holds the whole game. */
    private static boolean kept(Object holder, BlockEntity entity, int depth) {
        for (Class<?> type = holder == null ? null : holder.getClass(); type != null && ofMod(type);
                type = type.getSuperclass()) {
            for (Field field : type.getDeclaredFields()) {
                if (field.getType().isPrimitive() || Modifier.isStatic(field.getModifiers())) {
                    continue;
                }
                Object value = value(field, holder);
                if (value == entity || depth > 1 && !(value instanceof BlockEntity) && kept(value, entity, depth - 1)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static Object value(Field field, Object holder) {
        try {
            field.setAccessible(true);
            return field.get(holder);
        } catch (IllegalAccessException | RuntimeException unreadable) {
            return null;
        }
    }

    /** Whether a class comes from another archive than the game's own. */
    static boolean ofMod(Class<?> type) {
        java.security.CodeSource game = BlockEntity.class.getProtectionDomain().getCodeSource();
        java.security.CodeSource own = type.getProtectionDomain().getCodeSource();
        return game != null && own != null && own.getLocation() != null
                && !String.valueOf(game.getLocation()).equals(own.getLocation().toString());
    }
}
