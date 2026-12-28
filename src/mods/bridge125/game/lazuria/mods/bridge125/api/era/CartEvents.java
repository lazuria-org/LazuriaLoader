package lazuria.mods.bridge125.api.era;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import lazuria.mods.bridge125.api.forge.IMinecartCollisionHandler;
import lazuria.mods.bridge125.api.forge.IMinecartHandler;
import net.minecraft.block.Block;
import net.minecraft.block.RailBlock;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.entity.vehicle.MinecartEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;

/**
 * What Beta's minecart asks where Forge 1.2.5's minecart calls its hooks, while 1.2.5 mods are
 * installed (the loader's {@code forge-cart-sites} patch): the cart's kind at each test of
 * {@code type}, its speed limit and drag, whether it uses rails, the rail it passed, the minecart
 * handlers and the collision handler, and what it drops. Beta's own carts on Beta's own rails get Beta's
 * numbers back; a mod cart gets its Forge answers ({@link Carts}).
 */
public final class CartEvents {
    /** The method of Beta's minecart a {@code type} test is in. */
    public static final int TICK = 0;
    public static final int INTERACT = 1;
    public static final int DAMAGE = 2;
    public static final int PUSH = 3;
    /** The tick's second {@code type} test, where Beta turns a furnace cart's push along the rail. */
    public static final int PUSH_FORCES = 7;
    /** The place a tick that read none passes to {@link #updated}. */
    public static final int UNSET = Integer.MIN_VALUE;
    private static final List<IMinecartHandler> HANDLERS = new CopyOnWriteArrayList<>();
    /** Per cart class, whether a class below Beta's minecart declares Beta's {@code getSize()}. */
    private static final java.util.Map<Class<?>, Boolean> OWN_SIZE = new java.util.concurrent.ConcurrentHashMap<>();

    private CartEvents() {
    }

    public static void register(IMinecartHandler handler) {
        HANDLERS.add(handler);
    }

    /**
     * The kind ({@code type}) Beta's minecart tests at a site: Beta's own carts their field; a mod cart
     * powered in the tick, rideable, a storage cart (a non-empty inventory, as Forge opens it) or none
     * when clicked, rideable or powered when it pushes, and none when it breaks (it drops its own items).
     * In the tick a mod cart's {@code applyDragAndPushForces()} (at the empty cart's drag), and its own
     * {@code updatePushForces()}, run there instead of Beta's furnace code ({@link CartForces}), which would burn a
     * quarter of the fuel Forge's does ({@link #updated}).
     */
    public static int kind(MinecartEntity cart, int site) {
        if (Carts.beta(cart)) {
            return cart.type;
        }
        if (site == TICK) {
            CartForces.applyDragAndPushForces(cart);
            return 0;
        } else if (site == PUSH_FORCES && CartForces.updatesPushItself(cart)) {
            CartForces.updatePushForces(cart);
            return 0;
        } else if (site == PUSH_FORCES) {
            return Carts.isPoweredCart(cart) ? 2 : 0;
        } else if (site == INTERACT) {
            return Carts.canBeRidden(cart) ? 0 : cart.getSize() > 0 ? 1 : -1;
        } else if (site == PUSH) {
            return Carts.canBeRidden(cart) ? 0 : Carts.isPoweredCart(cart) ? 2 : -1;
        }
        return -1;
    }

    /**
     * The kind Beta's minecart tests when it saves or loads: Beta's own carts their field; a mod cart
     * powered (its push and fuel), else a storage cart when it has an inventory (its items). Forge's size
     * of a mod cart is its own override's, else none: Beta's minecart answers 27 for any cart.
     * {@code size} is the runtime name of Beta's {@code getSize()}.
     */
    public static int saved(MinecartEntity cart, String size) {
        if (Carts.beta(cart)) {
            return cart.type;
        }
        boolean own = OWN_SIZE.computeIfAbsent(cart.getClass(), type -> {
            for (Class<?> at = type; at != MinecartEntity.class; at = at.getSuperclass()) {
                for (java.lang.reflect.Method m : at.getDeclaredMethods()) { // an obfuscated name has overloads
                    if (m.getName().equals(size) && m.getParameterCount() == 0 && m.getReturnType() == int.class) {
                        return true;
                    }
                }
            }
            return false;
        });
        return Carts.isPoweredCart(cart) ? 2 : own && cart.getSize() > 0 ? 1 : 0;
    }

    /**
     * The end of Beta's cart save or load: a mod cart that is powered and has an inventory of its own size (Railcraft's
     * tunnel bore) keeps its items too, as Forge 1.2.5 saves both, where Beta's cart saves its fuel or its items.
     * Before, a bore's head, fuel, ballast and track were lost on each save. A mod cart's fuel is saved as an int, as
     * Forge's cart saves it (Beta's as a short); Beta's load reads it through {@link #shortOrInt}.
     */
    public static void poweredItems(MinecartEntity cart, net.minecraft.nbt.NbtCompound nbt, String size,
            boolean write) {
        if (Carts.beta(cart) || saved(cart, size) != 2) {
            return;
        }
        if (write) { // Forge 1.2.5 saves a powered cart's fuel as an int, Beta as a short
            nbt.putInt("Fuel", cart.fuel);
        }
        if (!OWN_SIZE.getOrDefault(cart.getClass(), false) || cart.getSize() <= 0) {
            return;
        }
        ItemStack[] items = Carts.inventory(cart);
        if (write) {
            net.minecraft.nbt.NbtList list = new net.minecraft.nbt.NbtList();
            for (int slot = 0; slot < items.length; slot++) {
                if (items[slot] != null) {
                    net.minecraft.nbt.NbtCompound stack = new net.minecraft.nbt.NbtCompound();
                    stack.putByte("Slot", (byte) slot);
                    items[slot].writeNbt(stack);
                    list.addElement(stack);
                }
            }
            nbt.put("Items", list);
            return;
        }
        net.minecraft.nbt.NbtList list = nbt.getList("Items");
        for (int i = 0; i < list.size(); i++) {
            net.minecraft.nbt.NbtCompound stack = (net.minecraft.nbt.NbtCompound) list.get(i);
            int slot = stack.getByte("Slot") & 255;
            if (slot < items.length) {
                items[slot] = new ItemStack(stack);
            }
        }
    }

    /** Beta's cart load reads its fuel: a short (Beta's own carts), or the int Forge 1.2.5 and a mod cart save. */
    public static short shortOrInt(net.minecraft.nbt.NbtCompound nbt, String key) {
        try {
            return nbt.getShort(key);
        } catch (ClassCastException forge) {
            return (short) nbt.getInt(key);
        }
    }

    /** Beta's on-rail test, with Forge's {@code canUseRail()}. */
    public static boolean onRail(int id, MinecartEntity cart) {
        return Rails.isRail(id) && Carts.canUseRail(cart);
    }

    /**
     * Beta's speed limit (0.4): on a rail the lower of the rail's {@code getRailMaxSpeed} and the cart's
     * {@code getMaxSpeedRail()}, else its ground or sideways air limit. Beta's 0.4 stays Beta's number for
     * Beta's own carts; a mod cart's limit is Forge's float (0.4F widens to 0.4000000059604645).
     */
    public static double maxSpeed(MinecartEntity cart) {
        World world = cart.world;
        int x = MathHelper.floor(cart.x);
        int y = MathHelper.floor(cart.y);
        int z = MathHelper.floor(cart.z);
        if (Rails.isRail(world, x, y - 1, z)) {
            y--;
        }
        int id = world.getBlock(x, y, z);
        float limit;
        if (onRail(id, cart)) {
            limit = Math.min(Rails.getRailMaxSpeed((RailBlock) Block.BY_ID[id], world, cart, x, y, z),
                    Carts.getMaxSpeedRail(cart));
        } else {
            Carts.State state = Carts.of(cart);
            limit = cart.onGround ? state.ground : state.airLateral;
        }
        return limit == 0.4F && Carts.beta(cart) ? 0.4 : limit;
    }

    /**
     * Beta's rail drag: a cart's own {@code getDrag()} where it declares one, else Beta's number; none after
     * an empty mod cart's {@code applyDragAndPushForces()}, which dragged it ({@link #kind}).
     */
    public static double drag(double beta, MinecartEntity cart) {
        if (!Carts.beta(cart) && beta == 0.9599999785423279) {
            return 1.0;
        }
        return Carts.beta(cart) || !Carts.dragsItself(cart) ? beta : Carts.getDrag(cart);
    }

    /** Beta's air drag: the cart's {@code dragAir} once a mod changed it from 0.95. */
    public static double airDrag(double beta, MinecartEntity cart) {
        double drag = Carts.of(cart).airDrag;
        return drag == 0.95 ? beta : drag;
    }

    /** The cart passed over the rail at a place: the rail's {@code onMinecartPass}. */
    public static void passed(MinecartEntity cart, int x, int y, int z) {
        Block block = Block.BY_ID[cart.world.getBlock(x, y, z)];
        if (block instanceof RailBlock && Carts.shouldDoRailFunctions(cart)) {
            Rails.onMinecartPass((RailBlock) block, cart.world, cart, x, y, z);
        }
    }

    /**
     * The end of a cart's tick: a mod cart's {@code updateFuel()}, then the minecart handlers. Railcraft puts its own
     * cart in the furnace cart's place, with forces of its own and Forge's {@code updateFuel()}: one coal drove it for
     * good.
     */
    public static void updated(MinecartEntity cart, int x, int y, int z) {
        if (x == UNSET) { // a jar-mod tick that ended on a path where it read no rail's place
            return;
        }
        if (!Carts.beta(cart)) {
            Carts.updateFuel(cart);
        }
        told(cart, x, y, z);
    }

    /** Forge's {@code ForgeHooks.onMinecartUpdate}: the minecart handlers hear of the cart's tick. */
    public static void told(MinecartEntity cart, int x, int y, int z) {
        for (IMinecartHandler handler : HANDLERS) {
            handler.onMinecartUpdate(cart, x, y, z);
        }
    }

    /** Whether a player's click on the cart ends with the minecart handlers (Forge's {@code onMinecartInteract}). */
    public static boolean interacted(MinecartEntity cart, PlayerEntity player) {
        return !interact(cart, player);
    }

    /** Forge's {@code ForgeHooks.onMinecartInteract}: whether the click goes on, as the handlers agree. */
    public static boolean interact(MinecartEntity cart, PlayerEntity player) {
        boolean goesOn = true;
        for (IMinecartHandler handler : HANDLERS) {
            boolean answer = handler.onMinecartInteract(cart, player, goesOn);
            goesOn = goesOn && answer;
        }
        return goesOn;
    }

    /** The handlers hear of a collision; with a collision handler set it collides instead of Beta. */
    public static boolean collided(MinecartEntity cart, Entity other) {
        touched(cart, other);
        IMinecartCollisionHandler collisions = Carts.getCollisionHandler();
        if (collisions == null) {
            return false;
        }
        collisions.onEntityCollision(cart, other);
        return true;
    }

    /** Forge's {@code ForgeHooks.onMinecartEntityCollision}: the minecart handlers hear of it. */
    public static void touched(MinecartEntity cart, Entity other) {
        for (IMinecartHandler handler : HANDLERS) {
            handler.onMinecartEntityCollision(cart, other);
        }
    }

    /** The cart's box against another entity, the collision handler's once one is set. */
    public static Box box(Box beta, MinecartEntity cart, Entity other) {
        IMinecartCollisionHandler collisions = Carts.getCollisionHandler();
        return collisions == null ? beta : collisions.getCollisionBox(cart, other);
    }

    /** The cart's own collision box, the collision handler's once one is set. */
    public static Box bounds(Box beta, MinecartEntity cart) {
        IMinecartCollisionHandler collisions = Carts.getCollisionHandler();
        return collisions == null ? beta : collisions.getBoundingBox(cart);
    }

    /** The box the cart looks for entities to push in, the collision handler's once one is set. */
    public static Box near(Box beta, MinecartEntity cart) {
        IMinecartCollisionHandler collisions = Carts.getCollisionHandler();
        return collisions == null ? beta : collisions.getMinecartCollisionBox(cart);
    }

    /** A broken cart's drop: Beta's for its own carts; a mod cart drops its Forge items ({@code dropCartAsItem}). */
    public static ItemEntity dropped(MinecartEntity cart, int id, int count, float offset) {
        if (Carts.beta(cart)) {
            return cart.dropItem(id, count, offset);
        }
        Carts.dropCartAsItem(cart);
        return null;
    }
}
