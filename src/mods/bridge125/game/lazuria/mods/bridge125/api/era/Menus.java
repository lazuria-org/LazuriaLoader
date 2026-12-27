package lazuria.mods.bridge125.api.era;

import lazuria.hooks.b173.Access;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.inventory.menu.InventoryMenu;
import net.minecraft.inventory.slot.CraftingResultSlot;
import net.minecraft.item.Item;
import net.minecraft.inventory.slot.InventorySlot;
import net.minecraft.item.ItemStack;

/** 1.2.5's {@code Container} members Beta lacks. */
public final class Menus {
    private Menus() {
    }

    /**
     * 1.2.5's {@code mergeItemStack}: moves as much of {@code stack} as fits into the menu's slots
     * {@code from} (inclusive) to {@code to} (exclusive), last slot first when {@code reverse}: first
     * onto stacks of the same item, then into the first empty slot. Returns whether anything moved.
     * Stacks of the same item with different tags do not merge. A mod menu that overrides it is asked instead.
     */
    public static boolean moveItem(InventoryMenu menu, ItemStack stack, int from, int to, boolean reverse) {
        java.lang.reflect.Method own = OWN.computeIfAbsent(menu.getClass(), Menus::own);
        return own != null ? (Boolean) Overrides.call(own, menu, stack, from, to, reverse)
                : merged(menu, stack, from, to, reverse);
    }

    /** 1.2.5's {@code mergeItemStack} as a mod menu class overrides it (its intermediary name), else {@code null}. */
    private static final java.util.Map<Class<?>, java.lang.reflect.Method> OWN =
            new java.util.concurrent.ConcurrentHashMap<>();

    private static java.lang.reflect.Method own(Class<?> type) {
        for (Class<?> at = type; at != null && at != InventoryMenu.class; at = at.getSuperclass()) {
            for (java.lang.reflect.Method method : at.getDeclaredMethods()) { // 1.2.5 keeps it protected
                if (method.getName().equals("m_27783919") && method.getReturnType() == boolean.class
                        && java.util.Arrays.equals(method.getParameterTypes(),
                                new Class<?>[] {ItemStack.class, int.class, int.class, boolean.class})) {
                    method.setAccessible(true);
                    return method;
                }
            }
        }
        return null;
    }

    private static boolean merged(InventoryMenu menu, ItemStack stack, int from, int to, boolean reverse) {
        boolean moved = false;
        int i = reverse ? to - 1 : from;
        if (stack.isStackable()) {
            while (stack.size > 0 && (reverse ? i >= from : i < to)) {
                InventorySlot slot = (InventorySlot) menu.slots.get(i);
                ItemStack there = slot.getItem();
                if (there != null && there.id == stack.id
                        && (!stack.hasCustomData() || stack.getDamage() == there.getDamage())
                        && ItemStacks.tagsEqual(stack, there)) {
                    int total = there.size + stack.size;
                    if (total <= stack.getMaxSize()) {
                        stack.size = 0;
                        there.size = total;
                        slot.markDirty();
                        moved = true;
                    } else if (there.size < stack.getMaxSize()) {
                        stack.size -= stack.getMaxSize() - there.size;
                        there.size = stack.getMaxSize();
                        slot.markDirty();
                        moved = true;
                    }
                }
                i += reverse ? -1 : 1;
            }
        }
        if (stack.size > 0) {
            for (i = reverse ? to - 1 : from; reverse ? i >= from : i < to; i += reverse ? -1 : 1) {
                InventorySlot slot = (InventorySlot) menu.slots.get(i);
                if (slot.getItem() == null) {
                    slot.setItem(stack.copy());
                    slot.markDirty();
                    stack.size = 0;
                    return true;
                }
            }
        }
        return moved;
    }

    /** {@code super.mergeItemStack}: 1.2.5's own merge. */
    public static boolean moveItemSuper(InventoryMenu menu, ItemStack stack, int from, int to, boolean reverse) {
        return merged(menu, stack, from, to, reverse);
    }

    /**
     * 1.2.5's {@code Item.setContainerItem(item)}: the item a used up ingredient leaves. 1.2.5 allows it on a
     * stackable item, which Beta's setter refuses, so the field is set through the loader's accessor.
     */
    public static Item containerItem(Item item, Item container) {
        Access.item_recipe_remainder_set(item, container);
        return item;
    }

    public static Item containerItemSuper(Item item, Item container) {
        return containerItem(item, container);
    }

    private static final Overrides LEAVES = new Overrides("m_04214921", ItemStack.class);
    /** The items there were before 1.2.5 content was built: Beta's own, which keep Beta's crafting grid. */
    private static Item[] beta;

    /** At {@code mod.init}, before the 1.2.5 constants and mods add items. */
    public static synchronized void betaItems() {
        beta = Item.BY_ID.clone();
    }

    /**
     * 1.2.5's {@code Item.doesContainerItemLeaveCraftingGrid(stack)}: the item's override; else true for a 1.2.5
     * item, as 1.2.5 answers, and false for Beta's own, whose containers Beta keeps in the grid.
     */
    public static boolean leavesGrid(Item item, ItemStack stack) {
        java.lang.reflect.Method own = LEAVES.of(item);
        if (own != null) {
            return (Boolean) Overrides.call(own, item, stack);
        }
        return leavesGridSuper(item, stack);
    }

    public static synchronized boolean leavesGridSuper(Item item, ItemStack stack) {
        return beta != null && (item.id >= beta.length || beta[item.id] != item);
    }

    /**
     * Beta's crafting result slot putting a used up ingredient's container item back, as 1.2.5's does: a container
     * that leaves the grid ({@link #leavesGrid}, asked of the used ingredient) goes to the player's inventory; one
     * that does not, or finds no room, goes into the grid when the ingredient's slot emptied (as Beta always puts
     * it), else the player drops it.
     */
    public static void remainder(Inventory grid, int slot, ItemStack container, CraftingResultSlot result,
            ItemStack used) {
        PlayerEntity player = (PlayerEntity) Access.crafting_result_slot_player(result);
        if (used != null && leavesGrid(used.getItem(), used) && player.inventory.addItem(container)) {
            return;
        }
        if (grid.getItem(slot) == null) {
            grid.setItem(slot, container);
        } else if (!player.inventory.addItem(container)) {
            player.dropItem(container);
        }
    }

    private static final Overrides BUTTON = new Overrides("m_69616359", PlayerEntity.class, int.class);

    /** The channel a guest's menu button click rides to its host; no 1.2.5 mod names it. */
    public static final String BUTTON_CHANNEL = "Lazuria125Button";

    /**
     * 1.2.5's {@code PlayerController.sendEnchantPacket(window, button)} ({@code clickMenuButton}): in a world of its
     * own the player's open menu answers the click ({@code Container.enchantItem}); on a guest of a Lazuria host the
     * click goes to the host (Beta's multiplayer has no packet for it, so the host's side channel carries it), whose
     * menu answers it for that guest and sends what changed ({@link #buttonFromGuest}).
     */
    public static void clickMenuButton(net.minecraft.client.ClientPlayerInteractionManager manager, int window,
            int button) {
        net.minecraft.client.Minecraft game = lazuria.mods.bridge125.api.ModLoader.getMinecraftInstance();
        if (game.player == null) {
            return;
        }
        if (manager instanceof net.minecraft.client.MultiplayerInteractionManager) {
            lazuria.mods.bridge125.api.Channels.send(BUTTON_CHANNEL, new byte[] {(byte) window, (byte) button});
            return;
        }
        press(game.player, window, button);
    }

    /** On the host: a guest's menu button click, as that guest's action; a click in another window is dropped. */
    public static void buttonFromGuest(PlayerEntity player, byte[] data) {
        if (data.length == 2) {
            press(player, data[0], data[1]);
        }
    }

    private static void press(PlayerEntity player, int window, int button) {
        InventoryMenu menu = player.menu;
        java.lang.reflect.Method own = BUTTON.of(menu);
        if (own != null && (byte) menu.networkId == (byte) window) {
            Overrides.call(own, menu, player, button);
            menu.updateListeners();
        }
    }

    private static final Overrides RETRY = new Overrides("m_43475020", int.class, int.class, boolean.class,
            PlayerEntity.class);
    private static final Overrides HANDLE = new Overrides("m_70125770", InventorySlot.class, int.class, int.class,
            boolean.class);

    /**
     * Beta's shift-click going round again while the moved stack's item is still in the slot: the menu's own 1.2.5
     * {@code retrySlotClick(slot, button, shift, player)}, else Beta's click again.
     */
    public static ItemStack retry(InventoryMenu menu, int slot, int button, boolean shift, PlayerEntity player) {
        java.lang.reflect.Method own = RETRY.of(menu);
        if (own == null) {
            return menu.onClickSlot(slot, button, shift, player);
        }
        Overrides.call(own, menu, slot, button, shift, player);
        return null;
    }

    public static void retrySlotClick(InventoryMenu menu, int slot, int button, boolean shift, PlayerEntity player) {
        retry(menu, slot, button, shift, player);
    }

    /** 1.2.5's {@code retrySlotClick}: the click again, as a shift-click. */
    public static void retrySlotClickSuper(InventoryMenu menu, int slot, int button, boolean shift,
            PlayerEntity player) {
        menu.onClickSlot(slot, button, true, player);
    }

    /**
     * Beta's menu screen sending a click on a slot: the screen's own 1.2.5 {@code handleMouseClick(slot, index,
     * button, shift)}, else Beta's click through the interaction manager.
     */
    public static ItemStack screenClick(net.minecraft.client.ClientPlayerInteractionManager manager, int window,
            int index, int button, boolean shift, PlayerEntity player,
            net.minecraft.client.gui.screen.inventory.menu.InventoryMenuScreen screen, InventorySlot slot) {
        java.lang.reflect.Method own = HANDLE.of(screen);
        if (own == null) {
            return manager.clickSlot(window, index, button, shift, player);
        }
        Overrides.call(own, screen, slot, index, button, shift);
        return null;
    }

    /**
     * A menu screen going: 1.2.5 tells the screen's own menu that it closed, where a mod's menu gives back what its
     * grid holds ({@code onCraftGuiClosed}). Beta tells the menu the player has open by then, their own again after
     * the inventory key or Escape, so a 1.2.5 mod's menu is told here, unless Beta is about to.
     */
    public static void closed(net.minecraft.client.ClientPlayerInteractionManager manager, int window, PlayerEntity player,
            net.minecraft.client.gui.screen.inventory.menu.InventoryMenuScreen screen) {
        boolean told = screen.menu == player.menu && !(manager instanceof net.minecraft.client.MultiplayerInteractionManager);
        if (!told && CodeSources.translated(screen.menu.getClass())) {
            screen.menu.close(player);
        }
        manager.closeMenu(window, player);
    }

    public static void handleMouseClick(net.minecraft.client.gui.screen.inventory.menu.InventoryMenuScreen screen,
            InventorySlot slot, int index, int button, boolean shift) {
        java.lang.reflect.Method own = HANDLE.of(screen);
        if (own != null) {
            Overrides.call(own, screen, slot, index, button, shift);
        } else {
            handleMouseClickSuper(screen, slot, index, button, shift);
        }
    }

    /** 1.2.5's default: the slot's own index when there is a slot, clicked in the screen's menu. */
    public static void handleMouseClickSuper(net.minecraft.client.gui.screen.inventory.menu.InventoryMenuScreen screen,
            InventorySlot slot, int index, int button, boolean shift) {
        net.minecraft.client.Minecraft game = lazuria.mods.bridge125.api.ModLoader.getMinecraftInstance();
        game.interactionManager.clickSlot(screen.menu.networkId, slot != null ? slot.index : index, button, shift,
                game.player);
    }
}
