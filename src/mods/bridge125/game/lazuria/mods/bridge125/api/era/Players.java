package lazuria.mods.bridge125.api.era;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

/**
 * 1.2.5's player members Beta lacks or keeps under another shape: the game mode, hunger, a dropped
 * stack's entity, a timed item use, the player's abilities, and the brewing and enchanting menus,
 * which Beta has no form of (opening one stops the game, naming it).
 */
public final class Players {
    /** 1.2.5's {@code Item.onFoodEaten(stack, world, player)}: the end of a timed use, as an item overrides it. */
    private static final Overrides FINISH = new Overrides("m_46510914", ItemStack.class, World.class,
            PlayerEntity.class);
    /** The stack each player began a timed use of, finished at the next game tick. */
    private static final Map<PlayerEntity, ItemStack> USING = new WeakHashMap<>();
    private static final Map<PlayerEntity, Object> ABILITIES = new WeakHashMap<>();

    private Players() {
    }

    /** 1.2.5's {@code canPlayerEdit(x, y, z)}: true for any player and place, as on Beta, which has no such check. */
    public static boolean canUseItemOn(PlayerEntity player, int x, int y, int z) {
        return true;
    }

    public static boolean canUseItemOnSuper(PlayerEntity player, int x, int y, int z) {
        return true;
    }

    /** 1.2.5's {@code canEat(alwaysEdible)}: Beta has no hunger, and its player eats food at any time. */
    public static boolean canEat(PlayerEntity player, boolean always) {
        return true;
    }

    /** 1.2.5's {@code isUsingItem()}: no, as Beta uses an item at once ({@link #useItem}). */
    public static boolean usingItem(PlayerEntity player) {
        return false;
    }

    /** 1.2.5's {@code stopUsingItem()}: what the player holds in use is let go; anything else was used at once. */
    public static void stopUsing(PlayerEntity player) {
        lazuria.mods.bridge125.api.era.moves.HeldUse.end(player);
    }

    private static final Overrides DURATION = new Overrides("m_35957506", ItemStack.class);

    /** A mod's call of 1.2.5's {@code Item.getMaxItemUseDuration(stack)}: the item's override, else a bow's or 0. */
    public static int useDuration(Item item, ItemStack stack) {
        Method own = DURATION.of(item);
        return own != null ? (Integer) Overrides.call(own, item, stack) : lazuria.mods.bridge125.api.era.moves.Bows.hour(item);
    }

    public static int useDurationSuper(Item item, ItemStack stack) {
        return 0;
    }

    /** 1.2.5's {@code PlayerController.isInCreativeMode()}: Beta's creative flag of the interaction manager. */
    public static boolean creativeInventory(net.minecraft.client.ClientPlayerInteractionManager manager) {
        return manager.creative;
    }

    /** 1.2.5's {@code WorldInfo.getGameType()}: survival (0), the one game mode Beta has. */
    public static int gameMode(net.minecraft.world.WorldData data) {
        return 0;
    }

    /** 1.2.5's {@code addExhaustion}: nothing, Beta has no hunger. */
    public static void addFatigue(PlayerEntity player, float exhaustion) {
    }

    /** 1.2.5's {@code dropPlayerItem(stack)}: Beta's drop, answering the item entity it spawned. */
    public static ItemEntity dropItem(PlayerEntity player, ItemStack stack) {
        if (stack == null) {
            return null;
        }
        player.dropItem(stack, false);
        List<?> entities = player.world.entities;
        for (int i = entities.size() - 1; i >= 0; i--) {
            Object entity = entities.get(i);
            if (entity instanceof ItemEntity && ((ItemEntity) entity).item == stack) {
                return (ItemEntity) entity;
            }
        }
        return null;
    }

    /**
     * 1.2.5's {@code setItemInUse(stack, ticks)}: Beta uses an item at once (its food heals on the
     * click), so the use ends at the next game tick, whatever its length ({@link #finishUses()}), but that of an item
     * that works while the button is down ({@code moves/HeldUse}).
     */
    public static synchronized void useItem(PlayerEntity player, ItemStack stack, int ticks) {
        if (!lazuria.mods.bridge125.api.era.moves.HeldUse.begin(player, stack, ticks)) {
            USING.put(player, stack);
        }
    }

    /** Whether the item does something at each tick of its use. */
    public static boolean worksInUse(Item item) {
        return USING_TICK.of(item) != null;
    }

    /** Whether the item does something as it is let go. */
    public static boolean letsGo(Item item) {
        return STOP.of(item) != null;
    }

    /** Forge's {@code Item.onUsingItemTick(stack, player, count)}, as an item overrides it. */
    private static final Overrides USING_TICK = new Overrides("onUsingItemTick", ItemStack.class, PlayerEntity.class,
            int.class);
    /** 1.2.5's {@code Item.onPlayerStoppedUsing(stack, world, player, count)}, as an item overrides it. */
    private static final Overrides STOP = new Overrides("m_20609920", ItemStack.class, World.class, PlayerEntity.class,
            int.class);

    /**
     * Each timed use begun since the last tick ends as a use run its whole length ends in 1.2.5: Forge's
     * {@code onUsingItemTick} is told of its one tick, then the item's {@code onFoodEaten} answers the stack the hand
     * holds next; an item that only overrides {@code onPlayerStoppedUsing} (a bow) is told it was let go with no time
     * left. The player must still hold the stack it began with.
     */
    public static void finishUses() {
        lazuria.mods.bridge125.api.era.moves.HeldUse.guests();
        List<Map.Entry<PlayerEntity, ItemStack>> ending;
        synchronized (Players.class) {
            ending = new ArrayList<>(USING.entrySet());
            USING.clear();
        }
        for (Map.Entry<PlayerEntity, ItemStack> use : ending) {
            PlayerEntity player = use.getKey();
            int slot = player.inventory.selectedSlot;
            ItemStack stack = held(player.inventory.items[slot], use.getValue());
            Item item = stack == null ? null : stack.getItem();
            if (item == null) {
                continue;
            }
            usingTick(item, stack, player, useDuration(item, stack));
            Method own = FINISH.of(item);
            Method stop = STOP.of(item);
            if (own == null && stop != null) {
                Overrides.call(stop, item, stack, player.world, player, 0);
            }
            if (own == null || player.inventory.items[slot] != stack) {
                continue;
            }
            int count = stack.size;
            ItemStack result = (ItemStack) Overrides.call(own, item, stack, player.world, player);
            if (result != stack || result.size != count) {
                player.inventory.items[slot] = result == null || result.size == 0 ? null : result;
            }
        }
    }

    /**
     * The stack a timed use goes on with: the one it began with, or an equal stack in its place. Beta's server, and a
     * Lazuria host for a guest, put a copy of the held stack in the hand after each use; 1.2.5's server leaves a stack
     * with a use time where it is, so its use ends on the stack the player holds. Equal is Beta's own test (item,
     * damage, size): a loader's stack data (StationAPI's, the bridge's tag) makes a copy unequal by
     * {@code ItemStack.matches}.
     */
    private static ItemStack held(ItemStack now, ItemStack began) {
        return now == began || now != null && now.id == began.id && now.getMetadata() == began.getMetadata()
                && now.size == began.size ? now : null;
    }

    /** Forge's {@code onUsingItemTick}: the item's override, else nothing. */
    public static void usingTick(Item item, ItemStack stack, PlayerEntity player, int count) {
        Method own = USING_TICK.of(item);
        if (own != null) {
            Overrides.call(own, item, stack, player, count);
        }
    }

    public static void usingTickSuper(Item item, ItemStack stack, PlayerEntity player, int count) {
        // Forge's item does nothing here
    }

    /** 1.2.5's {@code Item.onPlayerStoppedUsing}: the item's override, else nothing. */
    public static void stopUsing(Item item, ItemStack stack, World world, PlayerEntity player, int count) {
        Method own = STOP.of(item);
        if (own != null) {
            Overrides.call(own, item, stack, world, player, count);
        }
    }

    public static void stopUsingSuper(Item item, ItemStack stack, World world, PlayerEntity player, int count) {
        // 1.2.5's item does nothing here
    }

    /** 1.2.5's {@code InventoryPlayer.hasItem(id)}: whether a main slot holds an item of that number. */
    public static boolean contains(net.minecraft.entity.mob.player.PlayerInventory inventory, int id) {
        for (ItemStack stack : inventory.items) {
            if (stack != null && stack.id == id) {
                return true;
            }
        }
        return false;
    }

    /**
     * 1.2.5's {@code EntityPlayer.capabilities}: one per player, translated from the player's 1.2.5
     * JAR, as a survival player has them (Beta has no other game mode); {@code moves/Flight} flies one a mod lets.
     */
    public static synchronized Object abilities(PlayerEntity player) {
        Object abilities = ABILITIES.get(player);
        if (abilities == null) {
            try {
                abilities = Vanilla.type("C_81721916").getConstructor().newInstance();
            } catch (ReflectiveOperationException error) {
                throw new IllegalStateException("1.2.5 bridge: PlayerCapabilities", error);
            }
            ABILITIES.put(player, abilities);
        }
        return abilities;
    }

    /** The abilities of a player some mod asked for before; null for one no mod did, who has a new player's. */
    public static synchronized Object knownAbilities(PlayerEntity player) {
        return ABILITIES.get(player);
    }

    private static final Map<PlayerEntity, Object> HUNGER = new WeakHashMap<>();

    /**
     * 1.2.5's {@code EntityPlayer.getFoodStats()}: one per player, translated from the player's 1.2.5 JAR,
     * full as a new player's. Beta has no hunger: nothing drains it and no food fills it.
     */
    public static synchronized Object hunger(PlayerEntity player) {
        Object hunger = HUNGER.get(player);
        if (hunger == null) {
            try {
                hunger = Vanilla.type("C_21828899").getConstructor().newInstance();
            } catch (ReflectiveOperationException error) {
                throw new IllegalStateException("1.2.5 bridge: FoodStats", error);
            }
            HUNGER.put(player, hunger);
        }
        return hunger;
    }

    /** A mod's call of 1.2.5's {@code Item.onFoodEaten}: the item's override, else 1.2.5's default. */
    public static ItemStack finishUsing(Item item, ItemStack stack, World world, PlayerEntity player) {
        Method own = FINISH.of(item);
        return own != null ? (ItemStack) Overrides.call(own, item, stack, world, player)
                : finishUsingSuper(item, stack, world, player);
    }

    /** 1.2.5's default: the stack as it is; a food is eaten as Beta eats it, one of the stack healing the player. */
    public static ItemStack finishUsingSuper(Item item, ItemStack stack, World world, PlayerEntity player) {
        if (item instanceof net.minecraft.item.FoodItem) {
            stack.size--;
            player.heal(((net.minecraft.item.FoodItem) item).getHungerPoints());
        }
        return stack;
    }

    /** 1.2.5's brewing stand menu: Beta has no brewing, so the game stops, naming it. */
    public static void openBrewingStand(PlayerEntity player, BlockEntity stand) {
        throw new IllegalStateException("1.2.5 bridge: Beta 1.7.3 has no brewing: " + stand + " opened by " + player);
    }

    /** 1.2.5's enchanting table menu: Beta has no enchanting, so the game stops, naming it. */
    public static void openEnchantingTable(PlayerEntity player, int x, int y, int z) {
        throw new IllegalStateException("1.2.5 bridge: Beta 1.7.3 has no enchanting: the table at " + x + " " + y
                + " " + z + " opened by " + player);
    }

    /** {ground, air} per player, as 1.2.5 starts them, until a mod sets one. */
    private static final Map<PlayerEntity, float[]> SPEEDS = new WeakHashMap<>();

    /** The two speeds of a player a mod asked about, else null: Beta's own. */
    public static synchronized float[] knownSpeeds(PlayerEntity player) {
        return SPEEDS.isEmpty() ? null : SPEEDS.get(player);
    }

    private static float[] speeds(PlayerEntity player) {
        return SPEEDS.computeIfAbsent(player, p -> new float[] {0.1F, 0.02F});
    }

    /**
     * 1.2.5's {@code speedOnGround} and {@code speedInAir}: kept per player once a mod asks for one, and what Beta's
     * movement goes by from then on ({@code moves/Walk}).
     */
    public static synchronized float groundSpeed(PlayerEntity player) {
        return speeds(player)[0];
    }

    public static synchronized void groundSpeed(PlayerEntity player, float speed) {
        speeds(player)[0] = speed;
    }

    public static synchronized float airSpeed(PlayerEntity player) {
        return speeds(player)[1];
    }

    public static synchronized void airSpeed(PlayerEntity player, float speed) {
        speeds(player)[1] = speed;
    }

    private static final Overrides ACTION = new Overrides("m_23494551", ItemStack.class);

    /** 1.2.5's {@code ItemStack.getItemUseAction()}: the item's override, else none (1.2.5's first action). */
    public static Enum<?> useAction(ItemStack stack) {
        Item item = stack.getItem();
        Method own = ACTION.of(item);
        if (own != null) {
            return (Enum<?>) Overrides.call(own, item, stack);
        }
        return (Enum<?>) Vanilla.type("C_51467731").getEnumConstants()[0];
    }
}
