package lazuli.loader.adapter.bridge125.api.era;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import lazuli.loader.adapter.bridge125.api.forge.IMinecartCollisionHandler;
import net.minecraft.block.Block;
import net.minecraft.entity.vehicle.MinecartEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/**
 * Forge 1.2.5's minecart members on Beta's minecart: what a cart is ({@code canBeRidden},
 * {@code isStorageCart}, {@code isPoweredCart}), what it drops and is placed with, its drag and speed
 * limits, whether it uses rails, and the one collision handler. A mod cart's override is called, else
 * Forge's default on Beta's own fields; Forge's defaults answer by Beta's cart kind ({@code type}) for
 * Beta's own carts only. Beta's patched minecart asks the same members ({@link CartEvents}).
 */
public final class Carts {
    private static final Overrides RIDDEN = new Overrides("canBeRidden");
    private static final Overrides STORAGE = new Overrides("isStorageCart");
    private static final Overrides POWERED = new Overrides("isPoweredCart");
    private static final Overrides ITEM = new Overrides("getCartItem");
    private static final Overrides DROPPED = new Overrides("getItemsDropped");
    private static final Overrides DROP = new Overrides("dropCartAsItem");
    private static final Overrides RAIL = new Overrides("canUseRail");
    private static final Overrides SPEED = new Overrides("getMaxSpeedRail");
    private static final Overrides DRAG = new Overrides("getDrag");
    private static final Overrides FUEL = new Overrides("updateFuel");

    /** Forge's defaults a new cart takes; a mod may change them before it builds its carts. */
    static float defaultRail = 0.4F;
    static float defaultGround = 0.4F;
    static float defaultAirLateral = 0.4F;
    static float defaultAirVertical = -1.0F;
    static double defaultAirDrag = 0.95;
    private static IMinecartCollisionHandler collisions;

    /** A cart's Forge fields, which Beta's minecart lacks. */
    static final class State {
        float rail = defaultRail;
        float ground = defaultGround;
        float airLateral = defaultAirLateral;
        float airVertical = defaultAirVertical;
        double airDrag = defaultAirDrag;
        boolean usesRail = true;
        boolean pushable = true;
        boolean fuelled;
    }

    private static final Map<MinecartEntity, State> STATES = new WeakHashMap<>();

    private Carts() {
    }

    static synchronized State of(MinecartEntity cart) {
        return STATES.computeIfAbsent(cart, c -> new State());
    }

    /** Whether the cart is one of Beta's own three kinds, whose Forge answers follow {@code type}. */
    static boolean beta(MinecartEntity cart) {
        return cart.getClass() == MinecartEntity.class;
    }

    private static boolean ask(Overrides hook, MinecartEntity cart, boolean fallback) {
        Method own = hook.of(cart);
        return own != null ? (Boolean) Overrides.call(own, cart) : fallback;
    }

    public static boolean canBeRidden(MinecartEntity cart) {
        return ask(RIDDEN, cart, canBeRiddenSuper(cart));
    }

    public static boolean canBeRiddenSuper(MinecartEntity cart) {
        return beta(cart) && cart.type == 0;
    }

    public static boolean isStorageCart(MinecartEntity cart) {
        return ask(STORAGE, cart, isStorageCartSuper(cart));
    }

    public static boolean isStorageCartSuper(MinecartEntity cart) {
        return beta(cart) && cart.type == 1;
    }

    public static boolean isPoweredCart(MinecartEntity cart) {
        return ask(POWERED, cart, isPoweredCartSuper(cart));
    }

    public static boolean isPoweredCartSuper(MinecartEntity cart) {
        return beta(cart) && cart.type == 2;
    }

    public static boolean canUseRail(MinecartEntity cart) {
        return ask(RAIL, cart, canUseRailSuper(cart));
    }

    public static boolean canUseRailSuper(MinecartEntity cart) {
        return of(cart).usesRail;
    }

    public static void setCanUseRail(MinecartEntity cart, boolean uses) {
        of(cart).usesRail = uses;
    }

    public static boolean shouldDoRailFunctions(MinecartEntity cart) {
        return true;
    }

    public static int getMinecartType(MinecartEntity cart) {
        return cart.type;
    }

    /** The item that places the cart: the override, else the one registered for its class and kind. */
    public static ItemStack getCartItem(MinecartEntity cart) {
        Method own = ITEM.of(cart);
        return own != null ? (ItemStack) Overrides.call(own, cart) : getCartItemSuper(cart);
    }

    public static ItemStack getCartItemSuper(MinecartEntity cart) {
        return CartItems.itemFor(cart.getClass(), cart.type);
    }

    /** What the broken cart drops: the override, else a minecart and the chest or furnace of Beta's kind. */
    @SuppressWarnings("unchecked")
    public static List<ItemStack> getItemsDropped(MinecartEntity cart) {
        Method own = DROPPED.of(cart);
        return own != null ? (List<ItemStack>) Overrides.call(own, cart) : getItemsDroppedSuper(cart);
    }

    public static List<ItemStack> getItemsDroppedSuper(MinecartEntity cart) {
        List<ItemStack> items = new ArrayList<>();
        items.add(new ItemStack(Item.MINECART));
        if (cart.type == 1) {
            items.add(new ItemStack(Block.CHEST));
        } else if (cart.type == 2) {
            items.add(new ItemStack(Block.FURNACE));
        }
        return items;
    }

    public static void dropCartAsItem(MinecartEntity cart) {
        Method own = DROP.of(cart);
        if (own != null) {
            Overrides.call(own, cart);
        } else {
            dropCartAsItemSuper(cart);
        }
    }

    public static void dropCartAsItemSuper(MinecartEntity cart) {
        for (ItemStack stack : getItemsDropped(cart)) {
            cart.dropItem(stack, 0.0F);
        }
    }

    /** Forge's {@code getDrag()}: the cart's override, else 0.997 ridden and 0.96 empty, Beta's own drag. */
    public static double getDrag(MinecartEntity cart) {
        Method own = DRAG.declared(cart);
        return own != null ? (Double) Overrides.call(own, cart) : getDragSuper(cart);
    }

    public static double getDragSuper(MinecartEntity cart) {
        return cart.rider != null ? 0.997 : 0.96;
    }

    static boolean dragsItself(MinecartEntity cart) {
        return DRAG.declared(cart) != null;
    }

    /** Forge's {@code updateFuel()}: the override, else Beta's furnace cart burning its fuel down. */
    public static void updateFuel(MinecartEntity cart) {
        Method own = FUEL.declared(cart);
        if (own != null) {
            Overrides.call(own, cart);
        } else {
            updateFuelSuper(cart);
        }
    }

    public static void updateFuelSuper(MinecartEntity cart) {
        if (cart.fuel > 0) {
            cart.fuel--;
        }
        if (cart.fuel <= 0) {
            cart.pushX = 0.0;
            cart.pushZ = 0.0;
        }
        of(cart).fuelled = cart.fuel > 0;
    }

    static boolean fuelsItself(MinecartEntity cart) {
        return FUEL.declared(cart) != null;
    }

    public static float getMaxSpeedRail(MinecartEntity cart) {
        Method own = SPEED.of(cart);
        return own != null ? (Float) Overrides.call(own, cart) : getMaxSpeedRailSuper(cart);
    }

    public static float getMaxSpeedRailSuper(MinecartEntity cart) {
        return of(cart).rail;
    }

    public static IMinecartCollisionHandler getCollisionHandler() {
        return collisions;
    }

    public static void setCollisionHandler(IMinecartCollisionHandler handler) {
        collisions = handler;
    }

    /** 1.2.5's {@code hasFuel()}: Beta's furnace cart burns while it has fuel; a mod cart's flag as set. */
    public static boolean hasFuel(MinecartEntity cart) {
        return beta(cart) ? cart.fuel > 0 : of(cart).fuelled;
    }

    public static void setHasFuel(MinecartEntity cart, boolean fuelled) {
        of(cart).fuelled = fuelled;
    }

    /** 1.2.5's damage, hurt timer and swing side of a cart, Beta's public fields. */
    public static int getDamage(MinecartEntity cart) {
        return cart.damage;
    }

    public static int getDamagedTimer(MinecartEntity cart) {
        return cart.damagedTimer;
    }

    public static int getDamagedSwingDirection(MinecartEntity cart) {
        return cart.damagedSwingDir;
    }

    private static java.lang.reflect.Field slots;

    /** 1.2.5's protected {@code cartItems}: Beta's minecart keeps its inventory private, read here. */
    public static synchronized ItemStack[] inventory(MinecartEntity cart) {
        try {
            return (ItemStack[]) slots().get(cart);
        } catch (IllegalAccessException error) {
            throw new IllegalStateException("1.2.5 bridge: the minecart's inventory", error);
        }
    }

    /**
     * A mod cart's own {@code cartItems = new ItemStack[size]} (Railcraft's tunnel bore keeps 25 slots): Beta's
     * private inventory takes the array. Before, placing a bore stopped on the missing write.
     */
    public static synchronized void inventory(MinecartEntity cart, ItemStack[] items) {
        try {
            slots().set(cart, items);
        } catch (IllegalAccessException error) {
            throw new IllegalStateException("1.2.5 bridge: the minecart's inventory", error);
        }
    }

    private static java.lang.reflect.Field slots() {
        if (slots == null) {
            for (java.lang.reflect.Field field : MinecartEntity.class.getDeclaredFields()) {
                if (field.getType() == ItemStack[].class) {
                    field.setAccessible(true);
                    slots = field;
                }
            }
        }
        return slots;
    }
}
