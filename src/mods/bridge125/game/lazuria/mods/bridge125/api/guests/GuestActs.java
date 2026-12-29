package lazuria.mods.bridge125.api.guests;

import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.mob.player.ClientPlayerEntity;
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

    /** Runs the action as that guest's: the game's player and world are its own meanwhile. Any other player's runs as it is. */
    public static void as(PlayerEntity player, Runnable action) {
        if (!GuestKeys.isGuest(player) || !Boolean.TRUE.equals(lazuria.core.Hooks.fire("hosting.as-guest", player, action)
                .result())) {
            action.run();
        }
    }

    /**
     * A turn of a mod's code that reads its player's keys and moves it, for a guest: it finds the sneak key as the guest
     * holds it and no other, and the push and the step it gives stay the client's own. With {@code landing} the guest
     * stands as one that came down on the ground just now.
     */
    public static void turn(Object player, boolean landing, Runnable action) {
        ClientPlayerEntity guest = (ClientPlayerEntity) player;
        double[] motion = {guest.velocityX, guest.velocityY, guest.velocityZ};
        float step = guest.stepHeight;
        boolean ground = guest.onGround;
        net.minecraft.client.entity.mob.player.Input keys = guest.input;
        net.minecraft.client.entity.mob.player.Input lent = new net.minecraft.client.entity.mob.player.Input();
        lent.sneaking = landing || guest.isSneaking();
        guest.input = lent;
        if (landing) {
            guest.velocityY = -0.5;
            guest.onGround = true;
        }
        try {
            action.run();
        } finally {
            guest.input = keys;
            guest.stepHeight = step;
            guest.onGround = ground;
            guest.velocityX = motion[0];
            guest.velocityY = motion[1];
            guest.velocityZ = motion[2];
        }
    }

    /** The game's player and its world, for a mod's method that takes one: {@code (world, player)}. */
    public static Object[] here() {
        Minecraft game = lazuria.mods.bridge125.api.ModLoader.getMinecraftInstance();
        return new Object[] {game.world, game.player};
    }

    /** The number of an entity, the same on a host and its guests. */
    public static int numberOf(Object entity) {
        return ((net.minecraft.entity.Entity) entity).networkId;
    }

    public static int itemNumber(Object item) {
        return ((Item) item).id;
    }

    /** Sends a mod's message to each guest that sees the place the player stands at. */
    public static void tellNear(Object player, String channel, byte[] data) {
        PlayerEntity at = (PlayerEntity) player;
        lazuria.core.Hooks.fire("hosting.payload-near", at.world, (int) Math.floor(at.x), (int) Math.floor(at.z), channel, data);
    }

    /** On a guest's client: the other player of that number, or null. */
    public static Object other(int number) {
        Minecraft game = lazuria.mods.bridge125.api.ModLoader.getMinecraftInstance();
        for (Object each : game.world == null ? java.util.Collections.emptyList() : game.world.players) {
            if (each != game.player && ((PlayerEntity) each).networkId == number) {
                return each;
            }
        }
        return null;
    }

    /** How far over its feet the game's own player has its place, and looks from; another player's is at its feet. */
    private static final double EYES = 1.62;

    /** Runs an item's work in the other player's hand on this client alone, at a tick of its use or at a click. */
    public static void showUse(Object player, int number, boolean held) {
        Item item = number > 0 && number < Item.BY_ID.length ? Item.BY_ID[number] : null;
        if (item == null) {
            return;
        }
        PlayerEntity other = (PlayerEntity) player;
        ItemStack stack = new ItemStack(item);
        double feet = other.y;
        other.y += EYES - other.eyeHeight;
        try {
            if (held) {
                lazuria.mods.bridge125.api.era.Players.usingTick(item, stack, other, 1);
            } else {
                item.startUsing(stack, other.world, other);
            }
        } finally {
            other.y = feet;
        }
    }

    /** What a mod keeps with the world under that name, or null. */
    public static Object saved(Object world, Class<?> type, String name) {
        return ((net.minecraft.world.World) world).loadSavedData(type, name);
    }

    /** Has the world hold it under that name from here on, in place of what it had. */
    public static void save(Object world, String name, Object kept) {
        ((net.minecraft.world.World) world).setSavedData(name, (net.minecraft.world.saveddata.SavedData) kept);
    }

    /** Whether the player looks into the world with its gauges shown: no screen open, the interface not hidden. */
    public static boolean gauges() {
        Minecraft game = lazuria.mods.bridge125.api.ModLoader.getMinecraftInstance();
        return game.screen == null && !game.options.hideGui;
    }

    private static java.lang.ref.WeakReference<net.minecraft.world.World> viewed = new java.lang.ref.WeakReference<>(null);

    /** A world renderer of a mod's own draws the game's world, whichever that is now. */
    public static void view(Object renderer) {
        Minecraft game = lazuria.mods.bridge125.api.ModLoader.getMinecraftInstance();
        if (viewed.get() != game.world) {
            viewed = new java.lang.ref.WeakReference<>(game.world);
            ((net.minecraft.client.render.world.WorldRenderer) renderer).setWorld(game.world);
        }
    }

    /** Whether the client's player holds its jump key. */
    public static boolean jumps(Object player) {
        return ((ClientPlayerEntity) player).input != null && ((ClientPlayerEntity) player).input.jumping;
    }

    /** The guest holds its jump key, or let it go, as a thing it rides asks. */
    public static void jump(Object player, boolean down) {
        ((ClientPlayerEntity) player).input.jumping = down;
    }

    /** Whether the player rides one of that mod's entities. */
    public static boolean rides(Object player, Class<?> type) {
        return type.isInstance(((PlayerEntity) player).vehicle);
    }

    /** The number of the dimension a block entity stands in. */
    public static int dimensionOf(Object blockEntity) {
        return dimension(((BlockEntity) blockEntity).world);
    }

    /** The number of the world's dimension. */
    public static int dimension(Object world) {
        return ((net.minecraft.world.World) world).dimension.id;
    }

    /** An event of an item of that number and damage ({@code onNetworkEvent(damage, player, event)}). */
    public static void itemEvent(Object player, int id, int damage, int event) {
        tell(id > 0 && id < Item.BY_ID.length ? Item.BY_ID[id] : null, "onNetworkEvent", damage, player, event);
    }

    /** An event of the block entity there ({@code onNetworkEvent(player, event)}), within the guest's reach. */
    public static void blockEntityEvent(Object player, int dimension, int x, int y, int z, int event) {
        if (reaches(player, dimension, x, y, z)) {
            tell(((PlayerEntity) player).world.getBlockEntity(x, y, z), "onNetworkEvent", player, event);
        }
    }

    /** Whether the block is one the guest can click: near it, in its own world. */
    public static boolean reaches(Object player, int dimension, int x, int y, int z) {
        PlayerEntity guest = (PlayerEntity) player;
        return guest.world.dimension.id == dimension && near(guest, x + 0.5, y + 0.5, z + 0.5);
    }

    /** Whether the entity of that number is one the guest can click. */
    public static boolean reachesEntity(Object player, int dimension, int id) {
        PlayerEntity guest = (PlayerEntity) player;
        for (Object each : guest.world.dimension.id == dimension ? guest.world.entities : java.util.Collections.emptyList()) {
            net.minecraft.entity.Entity entity = (net.minecraft.entity.Entity) each;
            if (entity.networkId == id) {
                return near(guest, entity.x, entity.y, entity.z);
            }
        }
        return false;
    }

    private static boolean near(PlayerEntity guest, double x, double y, double z) {
        double dx = guest.x - x;
        double dy = guest.y - y;
        double dz = guest.z - z;
        return dx * dx + dy * dy + dz * dz <= REACH;
    }

    /** Hands a guest's message to the readers its mod has on the connection: a patch found that it asks what a guest may. */
    public static void handOn(Object connection, String channel, byte[] data) {
        lazuria.mods.bridge125.api.forge.MessageManager.getInstance().dispatchIncomingMessage(
                (net.minecraft.network.Connection) connection, channel, data);
    }

    /** A guest's message that carries a packet of a mod's own: handled when it is of that class, which a guest may send. */
    public static void packet(byte[] data, String type) throws ReflectiveOperationException, IOException {
        lazuria.mods.bridge125.api.ModPackets.received(data, type);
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

    static void tell(Object target, String name, Object... arguments) {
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
