package lazuria.mods.bridge125.api.guests;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/**
 * What a host does for a guest whose 1.2.5 mod told a server of it, for the patches of the mods that do
 * ({@code mods/patches}), which name no game class. The guest is the game's player while it runs.
 */
public final class GuestActs {
    /** How far a player reaches, squared: a block entity's event from further away is not that guest's click. */
    private static final double REACH = 64.0;

    private GuestActs() {
    }

    /** The keys the guest holds, a bit each, as the mod of that channel numbers them. */
    public static void keys(Object player, String channel, int keys) {
        GuestKeys.told((PlayerEntity) player, channel, keys);
    }

    /** An event of an item of that number and damage ({@code onNetworkEvent(damage, player, event)}). */
    public static void itemEvent(Object player, int id, int damage, int event) {
        tell(id > 0 && id < Item.BY_ID.length ? Item.BY_ID[id] : null, "onNetworkEvent", damage, player, event);
    }

    /** An event of the block entity there ({@code onNetworkEvent(player, event)}), within the guest's reach. */
    public static void blockEntityEvent(Object player, int dimension, int x, int y, int z, int event) {
        PlayerEntity guest = (PlayerEntity) player;
        double dx = guest.x - x - 0.5;
        double dy = guest.y - y - 0.5;
        double dz = guest.z - z - 0.5;
        if (guest.world.dimension.id == dimension && dx * dx + dy * dy + dz * dz <= REACH) {
            BlockEntity entity = guest.world.getBlockEntity(x, y, z);
            tell(entity, "onNetworkEvent", player, event);
        }
    }

    /** A method of the item the guest wears in that armor slot (0 the boots), by name: {@code (player, stack)}. */
    public static void worn(Object player, int slot, String method) {
        ItemStack stack = ((PlayerEntity) player).inventory.getArmor(slot);
        tell(stack == null ? null : stack.getItem(), method, player, stack);
    }

    /** A static method of a mod's class, by name: {@code (world, player)}. */
    public static void inWorld(Object player, Class<?> type, String method) {
        call(type, null, method, ((PlayerEntity) player).world, player);
    }

    private static void tell(Object target, String name, Object... arguments) {
        if (target != null) {
            call(target.getClass(), target, name, arguments);
        }
    }

    /** Calls the public method of that name that takes these arguments; nothing when the class has none. */
    private static void call(Class<?> type, Object target, String name, Object... arguments) {
        for (Method method : type.getMethods()) {
            if (method.getName().equals(name) && takes(method.getParameterTypes(), arguments)) {
                try {
                    method.setAccessible(true);
                    method.invoke(target, arguments);
                } catch (InvocationTargetException error) {
                    throw error.getCause() instanceof RuntimeException ? (RuntimeException) error.getCause()
                            : new IllegalStateException(error.getCause());
                } catch (IllegalAccessException error) {
                    throw new IllegalStateException(error);
                }
                return;
            }
        }
    }

    private static boolean takes(Class<?>[] types, Object[] arguments) {
        if (types.length != arguments.length) {
            return false;
        }
        for (int i = 0; i < types.length; i++) {
            if (!(types[i] == int.class ? arguments[i] instanceof Integer : types[i].isInstance(arguments[i]))) {
                return false;
            }
        }
        return true;
    }
}
